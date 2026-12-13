package com.unhooked.app.service.permissions

/** Everything Unhooked asks for during setup (spec §6), in the order it asks. */
enum class PermissionKind(
    /** Needed for basic protection. Missing ones show the "Protection is off" banner. */
    val required: Boolean,
) {
    ACCESSIBILITY(required = true),
    USAGE_ACCESS(required = true),
    DEVICE_ADMIN(required = true),
    ADULT_FILTER(required = false),
    NOTIFICATIONS(required = false),
    BATTERY(required = false),
}

data class PermissionStatus(val kind: PermissionKind, val granted: Boolean)

val List<PermissionStatus>.missingRequired: List<PermissionKind>
    get() = filter { it.kind.required && !it.granted }.map { it.kind }
