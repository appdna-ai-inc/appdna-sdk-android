package ai.appdna.sdk.onboarding

/**
 * 🔴 THE USER'S PASSWORD WAS BEING WRITTEN TO DISK **AND UPLOADED TO THE ANALYTICS BACKEND.**
 *
 * When the user tapped the button on a `login` / `register` / `change_password` step, the renderer
 * handed the raw field map — the values they had just typed, PASSWORD INCLUDED — to two sinks:
 *
 *  1. `responses[step.id] = data`, then `SessionDataStore.setOnboardingResponses(...)`, which persists
 *     to `SharedPreferences` in plaintext. And `TemplateEngine` folds that bucket into the `{{…}}`
 *     namespace — the same path that once rendered one user's name into another user's paywall copy.
 *     The password was one `{{onboarding.password}}` away from being DISPLAYED.
 *
 *  2. `onStepCompleted(...)` → the `onboarding_step_completed` event, whose properties carry
 *     `"selection_data" to data` verbatim (`OnboardingFlowManager.kt`). That event is enqueued,
 *     uploaded, and lands in `raw.sdk_events` — so every login attempt shipped an end-user's plaintext
 *     password into the warehouse, and kept it there.
 *
 * Neither sink needs the secret. The one party that does — the host — still receives it in full, via
 * the delegate's `stepData` in `onBeforeStepAdvance`, which is how it actually signs the user in.
 *
 * The discriminator is STRUCTURAL, taken from the console's own schema (`flow.schema.ts`): a content
 * block of type `input_password`, or a form field of type `password`. It is deliberately NOT a name
 * match on the field id — `fieldId.contains("password")` would miss `pwd` and would happily redact a
 * field called `password_hint`. Mirrors iOS `AuthSecretRedactor` exactly.
 */
internal object AuthSecretRedactor {

    /**
     * Block types whose VALUE is a secret and must never be persisted or emitted.
     *
     * 🔴 `otp_input` WAS MISSING — a `verify_otp` step captures the one-time code in an `otp_input`
     * block into the same `inputValues` map, so the code shipped to `selection_data` → `raw.sdk_events`.
     * A one-time code is a credential; it belongs here beside `input_password`.
     */
    private val SECRET_BLOCK_TYPES = setOf("input_password", "otp_input")

    /**
     * The field ids on this step whose values are secrets — INCLUDING nested blocks.
     *
     * 🔴 THE ORIGINAL SCAN WAS TOP-LEVEL ONLY, so a password inside a `row` / `stack` (its
     * `children` / `stack_children`) sailed past it, while the renderer wrote it into the same shared
     * `inputValues` map. `flow.schema.ts` validates content blocks as `z.array(z.unknown())`, so
     * nothing rejects a nested `input_password`. This walks the whole tree.
     */
    fun secretFieldIds(step: OnboardingStep): Set<String> {
        val ids = mutableSetOf<String>()
        collectSecretBlockIds(allBlocks(step), ids)
        step.config.fields
            ?.filter { it.type == FormFieldType.PASSWORD }
            ?.forEach { ids.add(it.id) }
        return ids
    }

    /** SPEC-564 ("Redact on auth steps"): contact fields redacted on an auth step, and only there. */
    private val CONTACT_BLOCK_TYPES = setOf("input_email", "input_phone")
    private val CONTACT_FIELD_TYPES = setOf(FormFieldType.EMAIL, FormFieldType.PHONE)

    /**
     * SPEC-564 — is this a sign-in / sign-up / account step? True when any button, child button or `social_login`
     * on it (any depth, sheets included) carries an action from [AuthActionPolicy.delegateRequiredActions], or the
     * step has a `social_login` block. Structural, like the secret scan. iOS `AuthSecretRedactor.isAuthStep`.
     */
    fun isAuthStep(step: OnboardingStep): Boolean {
        fun walk(blocks: List<ContentBlock>?): Boolean = blocks?.any { block ->
            block.type == "social_login" ||
                (block.action != null && block.action in AuthActionPolicy.delegateRequiredActions) ||
                walk(block.children) || walk(block.stack_children)
        } ?: false
        return walk(allBlocks(step))
    }

    /** Secrets on any step, plus email / phone on an auth step: what only the host's handler may receive. */
    fun redactedFieldIds(step: OnboardingStep): Set<String> {
        val ids = secretFieldIds(step).toMutableSet()
        if (!isAuthStep(step)) return ids
        fun walk(blocks: List<ContentBlock>?) {
            blocks?.forEach { block ->
                if (block.type in CONTACT_BLOCK_TYPES) ids.add(block.field_id ?: block.id)
                walk(block.children)
                walk(block.stack_children)
            }
        }
        walk(allBlocks(step))
        step.config.fields?.filter { it.type in CONTACT_FIELD_TYPES }?.forEach { ids.add(it.id) }
        return ids
    }

    /** The step's blocks plus its sheets' blocks (a sheet writes into the same `inputValues`). */
    private fun allBlocks(step: OnboardingStep): List<ContentBlock> =
        (step.config.content_blocks ?: emptyList<ContentBlock>()) +
            (step.config.sheets ?: emptyList<StepSheet>()).flatMap { it.content_blocks }

    /**
     * SPEC-564 — [blocks] with every secret-typed block removed, at any depth: the gate a `reset_password` press runs.
     * Resetting a password must not require typing one. iOS `AuthSecretRedactor.withoutSecretBlocks`.
     */
    fun withoutSecretBlocks(blocks: List<ContentBlock>): List<ContentBlock> = blocks
        .filter { it.type !in SECRET_BLOCK_TYPES }
        .map { b ->
            b.copy(
                children = b.children?.let { kotlinx.collections.immutable.persistentListOf<ContentBlock>().addAll(withoutSecretBlocks(it)) },
                stack_children = b.stack_children?.let { kotlinx.collections.immutable.persistentListOf<ContentBlock>().addAll(withoutSecretBlocks(it)) },
            )
        }

    /**
     * SPEC-564 — [blocks] without the sign-in credentials (secret blocks and email / phone inputs), at any depth: the
     * gate a `social_login` press runs. The provider supplies the identity, so a sign-in step's required Email and
     * Password must not stop "Continue with Google"; any other required field on the step still gates it.
     */
    fun withoutCredentialBlocks(blocks: List<ContentBlock>): List<ContentBlock> = blocks
        .filter { it.type !in SECRET_BLOCK_TYPES && it.type !in CONTACT_BLOCK_TYPES }
        .map { b ->
            b.copy(
                children = b.children?.let { kotlinx.collections.immutable.persistentListOf<ContentBlock>().addAll(withoutCredentialBlocks(it)) },
                stack_children = b.stack_children?.let { kotlinx.collections.immutable.persistentListOf<ContentBlock>().addAll(withoutCredentialBlocks(it)) },
            )
        }

    /** Is this block type a secret (its value must never be persisted or emitted)? */
    fun isSecretBlockType(type: String): Boolean = type in SECRET_BLOCK_TYPES

    private fun collectSecretBlockIds(blocks: List<ContentBlock>?, ids: MutableSet<String>) {
        blocks?.forEach { block ->
            if (block.type in SECRET_BLOCK_TYPES) ids.add(block.field_id ?: block.id)
            collectSecretBlockIds(block.children, ids)
            collectSecretBlockIds(block.stack_children, ids)
        }
    }

    /**
     * [data] with every redacted value removed: secrets on every step, and email / phone on an auth step (SPEC-564).
     *
     * The keys are DROPPED, not masked: a `"password" to "••••"` left in the template namespace is
     * still a lie a host could render, and still a field a dbt model could learn to expect.
     */
    fun redact(data: Map<String, Any>?, step: OnboardingStep): Map<String, Any>? {
        if (data == null) return null
        val redacted = redactedFieldIds(step)
        if (redacted.isEmpty()) return data
        return data.filterKeys { it !in redacted }
    }
}

/**
 * SPEC-564 — a `reset_password` button whose `action_value` names a step opens that step at once: no host call, no
 * gate, nothing collected. The renderer hands the target up under [KEY]; the flow host resolves it.
 * iOS `ForgotPasswordStep`.
 */
internal object ForgotPasswordStep {
    const val KEY = "__appdna_open_step"

    fun target(actionValue: String?): String? = actionValue?.trim()?.takeIf { it.isNotEmpty() }

    /** The index of the step the submission asks to open; null when none, unknown, or the current step. */
    fun targetIndex(data: Map<String, Any>?, flow: OnboardingFlowConfig, currentIndex: Int): Int? {
        val id = data?.get(KEY) as? String ?: return null
        val index = flow.steps.indexOfFirst { it.id == id }
        return index.takeIf { it >= 0 && it != currentIndex }
    }
}

/** SPEC-564 — the authored `auth_success_link` for a press. iOS `AuthSuccessLink.resolve`. */
internal object AuthSuccessLink {
    fun resolve(step: OnboardingStep?, pressedButtonId: String?, action: String?): String? {
        step ?: return null
        val all = mutableListOf<ContentBlock>()
        fun flatten(blocks: List<ContentBlock>?) {
            blocks?.forEach { all.add(it); flatten(it.children); flatten(it.stack_children) }
        }
        flatten(step.config.content_blocks)
        step.config.sheets?.forEach { flatten(it.content_blocks) }
        fun link(block: ContentBlock): String? = block.auth_success_link?.trim()?.takeIf { it.isNotEmpty() }
        if (pressedButtonId != null) all.firstOrNull { it.id == pressedButtonId }?.let(::link)?.let { return it }
        action ?: return null
        if (action == "social_login") all.firstOrNull { it.type == "social_login" }?.let(::link)?.let { return it }
        val candidates = all.filter { it.action == action }.mapNotNull(::link)
        return candidates.singleOrNull()
    }
}
