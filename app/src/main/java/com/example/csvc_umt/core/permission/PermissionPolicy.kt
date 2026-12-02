package com.example.csvc_umt.core.permission

/** Candidate actions only control entry to a feature. Backend remains authoritative. */
@ConsistentCopyVisibility
data class PermissionPolicy
private constructor(private val candidates: Set<String>, private val fingerprint: String?) {
    constructor(
        actions: Collection<String> = emptyList(),
        fingerprint: String? = null,
    ) : this(actions.toSet(), fingerprint)

    fun hasAny(vararg actions: String): Boolean = actions.any { it in candidates }

    fun hasAll(vararg actions: String): Boolean =
        actions.isNotEmpty() && actions.all { it in candidates }

    /** Only pass allowedActions from the current server record/task, not candidates. */
    fun canActOnTarget(action: String, allowedActions: Collection<String>): Boolean {
        return action in candidates && action in allowedActions
    }
}
