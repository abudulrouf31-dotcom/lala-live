package com.example.data.live

import androidx.annotation.Keep
import com.example.data.LiveRoom
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp

/**
 * Room-scoped RBAC roles for LALA LIVE Phase 6.
 * Strict hierarchy: OWNER (3) > ADMIN (2) > MODERATOR (1) > REGULAR_USER (0).
 */
enum class RoomRole(
    val wireValue: String,
    val label: String,
    val rank: Int
) {
    OWNER("owner", "Owner", 3),
    ADMIN("admin", "Admin", 2),
    MODERATOR("moderator", "Moderator", 1),
    REGULAR_USER("user", "Regular User", 0);

    companion object {
        fun fromWire(value: String?): RoomRole =
            entries.firstOrNull { it.wireValue.equals(value?.trim(), ignoreCase = true) } ?: REGULAR_USER
    }
}

/**
 * Backend-persisted ban durations for live rooms.
 * Temporary bans expire automatically via expiresAtMillis <= nowMs.
 * Lifetime bans remain active indefinitely until removed by an authorized Room Owner.
 */
enum class RoomBanDuration(
    val key: String,
    val label: String,
    val durationMillis: Long,
    val lifetime: Boolean
) {
    ONE_MINUTE("1m", "1 Minute", 60_000L, false),
    ONE_HOUR("1h", "1 Hour", 3_600_000L, false),
    ONE_DAY("1d", "1 Day", 86_400_000L, false),
    SEVEN_DAYS("7d", "7 Days", 604_800_000L, false),
    LIFETIME("lifetime", "Lifetime", 0L, true);

    companion object {
        fun fromKey(key: String?): RoomBanDuration =
            entries.firstOrNull { it.key.equals(key?.trim(), ignoreCase = true) } ?: ONE_HOUR
    }
}

/**
 * Granular, owner-configurable permissions for Room Admins (and Moderators).
 * Stored directly on liveRooms/{roomId}/roles/{targetUid} and enforced in firestore.rules.
 */
@Keep
@IgnoreExtraProperties
data class RoomAdminPermissions(
    val canMuteUsers: Boolean = true,
    val canModerateChat: Boolean = true,
    val canRemoveUsers: Boolean = true,
    val canManageSeatRequests: Boolean = true,
    val canManageAnnouncements: Boolean = false
) {
    companion object {
        fun defaultForRole(role: RoomRole): RoomAdminPermissions = when (role) {
            RoomRole.OWNER -> RoomAdminPermissions(
                canMuteUsers = true,
                canModerateChat = true,
                canRemoveUsers = true,
                canManageSeatRequests = true,
                canManageAnnouncements = true
            )
            RoomRole.ADMIN -> RoomAdminPermissions(
                canMuteUsers = true,
                canModerateChat = true,
                canRemoveUsers = true,
                canManageSeatRequests = true,
                canManageAnnouncements = false
            )
            RoomRole.MODERATOR -> RoomAdminPermissions(
                canMuteUsers = true,
                canModerateChat = true,
                canRemoveUsers = false,
                canManageSeatRequests = false,
                canManageAnnouncements = false
            )
            RoomRole.REGULAR_USER -> RoomAdminPermissions(
                canMuteUsers = false,
                canModerateChat = false,
                canRemoveUsers = false,
                canManageSeatRequests = false,
                canManageAnnouncements = false
            )
        }
    }
}

/**
 * Firestore document: liveRooms/{roomId}/roles/{targetUid}
 * Single source of truth for Room Admin & Moderator assignments and configurable permissions.
 */
@Keep
@IgnoreExtraProperties
data class RoomRoleAssignment(
    @DocumentId val id: String = "",
    val roomId: String = "",
    val targetUid: String = "",
    val displayName: String = "",
    val avatarUri: String? = null,
    val role: String = RoomRole.ADMIN.wireValue, // "admin" | "moderator"
    val assignedByUid: String = "",
    val canMuteUsers: Boolean = true,
    val canModerateChat: Boolean = true,
    val canRemoveUsers: Boolean = true,
    val canManageSeatRequests: Boolean = true,
    val canManageAnnouncements: Boolean = false,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    fun resolvedRole(): RoomRole = RoomRole.fromWire(role)

    fun toPermissions(): RoomAdminPermissions = RoomAdminPermissions(
        canMuteUsers = canMuteUsers,
        canModerateChat = canModerateChat,
        canRemoveUsers = canRemoveUsers,
        canManageSeatRequests = canManageSeatRequests,
        canManageAnnouncements = canManageAnnouncements
    )
}

/**
 * Firestore document: liveRooms/{roomId}/bans/{targetUid}
 * Persists timed (1m, 1h, 1d, 7d) and Lifetime room bans with automatic expiry check.
 */
@Keep
@IgnoreExtraProperties
data class RoomBanRecord(
    @DocumentId val id: String = "",
    val roomId: String = "",
    val targetUid: String = "",
    val targetName: String = "",
    val bannedByUid: String = "",
    val bannedByName: String = "",
    val bannedByRole: String = RoomRole.OWNER.wireValue,
    val durationKey: String = RoomBanDuration.ONE_HOUR.key, // 1m | 1h | 1d | 7d | lifetime
    val lifetime: Boolean = false,
    val reason: String = "",
    val bannedAtMillis: Long = 0L,
    val expiresAtMillis: Long = 0L, // 0L when lifetime == true
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    fun resolvedDuration(): RoomBanDuration = RoomBanDuration.fromKey(durationKey)

    fun isPermanent(): Boolean = lifetime || durationKey.equals(RoomBanDuration.LIFETIME.key, ignoreCase = true)

    fun isActiveAt(nowMillis: Long): Boolean {
        if (isPermanent()) return true
        return expiresAtMillis > nowMillis
    }

    fun remainingMillisAt(nowMillis: Long): Long {
        if (isPermanent()) return Long.MAX_VALUE
        return (expiresAtMillis - nowMillis).coerceAtLeast(0L)
    }
}

enum class RoomPermissionAction {
    ASSIGN_ADMINS,
    REMOVE_ADMINS,
    ASSIGN_MODERATORS,
    REMOVE_MODERATORS,
    MUTE_OR_UNMUTE_USERS,
    DELETE_CHAT_MESSAGE,
    CLEAR_ROOM_CHAT,
    KICK_USER,
    TEMP_BAN_USER,
    LIFETIME_BAN_USER,
    UNBAN_TEMP_USER,
    UNBAN_LIFETIME_USER,
    MANAGE_AUDIO_SEATS,
    MANAGE_SEAT_REQUESTS,
    MANAGE_SEAT_INVITATIONS,
    MANAGE_ANNOUNCEMENTS
}

/**
 * Deterministic, pure room RBAC & ban enforcement engine.
 * Mirrors the exact constraints enforced on the backend in firestore.rules.
 */
object RoomPermissionEngine {

    /** Resolves a user's effective RoomRole within a room. */
    fun resolveRole(
        room: LiveRoom,
        uid: String,
        roleAssignments: List<RoomRoleAssignment>
    ): RoomRole {
        if (uid.isBlank()) return RoomRole.REGULAR_USER
        if (room.hostUid == uid) return RoomRole.OWNER
        val assigned = roleAssignments.firstOrNull { it.targetUid == uid || it.id == uid }
        if (assigned != null) {
            return when (assigned.resolvedRole()) {
                RoomRole.ADMIN -> RoomRole.ADMIN
                RoomRole.MODERATOR -> RoomRole.MODERATOR
                else -> RoomRole.REGULAR_USER
            }
        }
        // Backward compatibility for legacy rooms with moderatorUids prior to role doc creation
        if (uid in room.moderatorUids) return RoomRole.MODERATOR
        return RoomRole.REGULAR_USER
    }

    /** Resolves a user's active configurable permissions inside the room. */
    fun resolvePermissions(
        room: LiveRoom,
        uid: String,
        roleAssignments: List<RoomRoleAssignment>
    ): RoomAdminPermissions {
        val role = resolveRole(room, uid, roleAssignments)
        if (role == RoomRole.OWNER) return RoomAdminPermissions.defaultForRole(RoomRole.OWNER)
        if (role == RoomRole.REGULAR_USER) return RoomAdminPermissions.defaultForRole(RoomRole.REGULAR_USER)
        val assigned = roleAssignments.firstOrNull { it.targetUid == uid || it.id == uid }
        return assigned?.toPermissions() ?: RoomAdminPermissions.defaultForRole(role)
    }

    /** Evaluates whether actorRole + actorPermissions can perform an action (optionally targeting another user). */
    fun canPerform(
        action: RoomPermissionAction,
        actorRole: RoomRole,
        actorPermissions: RoomAdminPermissions,
        targetRole: RoomRole? = null,
        isPlatformCeo: Boolean = false
    ): Boolean {
        if (isPlatformCeo) return true
        // Nobody can ever target the Room Owner with punitive actions
        if (targetRole == RoomRole.OWNER && action in setOf(
                RoomPermissionAction.MUTE_OR_UNMUTE_USERS,
                RoomPermissionAction.KICK_USER,
                RoomPermissionAction.TEMP_BAN_USER,
                RoomPermissionAction.LIFETIME_BAN_USER,
                RoomPermissionAction.REMOVE_ADMINS,
                RoomPermissionAction.REMOVE_MODERATORS
            )
        ) {
            return false
        }
        // Non-owners cannot mute/kick/ban users of equal or higher rank (Admin cannot remove another Admin)
        if (targetRole != null && actorRole != RoomRole.OWNER && action in setOf(
                RoomPermissionAction.MUTE_OR_UNMUTE_USERS,
                RoomPermissionAction.KICK_USER,
                RoomPermissionAction.TEMP_BAN_USER,
                RoomPermissionAction.LIFETIME_BAN_USER
            ) && actorRole.rank <= targetRole.rank
        ) {
            return false
        }

        return when (action) {
            RoomPermissionAction.ASSIGN_ADMINS,
            RoomPermissionAction.REMOVE_ADMINS,
            RoomPermissionAction.ASSIGN_MODERATORS,
            RoomPermissionAction.REMOVE_MODERATORS,
            RoomPermissionAction.LIFETIME_BAN_USER,
            RoomPermissionAction.UNBAN_LIFETIME_USER,
            RoomPermissionAction.MANAGE_AUDIO_SEATS -> actorRole == RoomRole.OWNER

            RoomPermissionAction.MUTE_OR_UNMUTE_USERS ->
                actorRole == RoomRole.OWNER ||
                    ((actorRole == RoomRole.ADMIN || actorRole == RoomRole.MODERATOR) && actorPermissions.canMuteUsers)

            RoomPermissionAction.DELETE_CHAT_MESSAGE,
            RoomPermissionAction.CLEAR_ROOM_CHAT ->
                actorRole == RoomRole.OWNER ||
                    ((actorRole == RoomRole.ADMIN || actorRole == RoomRole.MODERATOR) && actorPermissions.canModerateChat)

            RoomPermissionAction.KICK_USER,
            RoomPermissionAction.TEMP_BAN_USER,
            RoomPermissionAction.UNBAN_TEMP_USER ->
                actorRole == RoomRole.OWNER ||
                    (actorRole == RoomRole.ADMIN && actorPermissions.canRemoveUsers)

            RoomPermissionAction.MANAGE_SEAT_REQUESTS,
            RoomPermissionAction.MANAGE_SEAT_INVITATIONS ->
                actorRole == RoomRole.OWNER ||
                    (actorRole == RoomRole.ADMIN && actorPermissions.canManageSeatRequests)

            RoomPermissionAction.MANAGE_ANNOUNCEMENTS ->
                actorRole == RoomRole.OWNER ||
                    (actorRole == RoomRole.ADMIN && actorPermissions.canManageAnnouncements)
        }
    }

    /** Computes backend-persisted ban payload timestamps for a given duration. */
    fun computeBanExpiryMillis(duration: RoomBanDuration, nowMillis: Long): Long {
        return if (duration.lifetime) 0L else nowMillis + duration.durationMillis
    }

    /** Evaluates whether a user is blocked from entering or participating in the room at nowMillis. */
    fun isUserActivelyBanned(
        room: LiveRoom,
        uid: String,
        banRecord: RoomBanRecord?,
        nowMillis: Long = System.currentTimeMillis()
    ): Boolean {
        if (uid.isBlank() || room.hostUid == uid) return false
        if (banRecord != null) {
            return banRecord.isActiveAt(nowMillis)
        }
        return false
    }

    /** Returns a clear, user-facing ban message showing remaining duration or permanent status. */
    fun formatBanNotice(ban: RoomBanRecord, nowMillis: Long = System.currentTimeMillis()): String {
        if (ban.isPermanent()) {
            val reasonPart = ban.reason.takeIf { it.isNotBlank() }?.let { " Reason: $it." }.orEmpty()
            return "You are permanently banned from this room by the owner.$reasonPart"
        }
        val remainingMs = ban.remainingMillisAt(nowMillis)
        if (remainingMs <= 0L) return "Your room ban has expired."
        val formatted = formatDurationRemaining(remainingMs)
        val reasonPart = ban.reason.takeIf { it.isNotBlank() }?.let { " Reason: $it." }.orEmpty()
        return "You are banned from this room for $formatted.$reasonPart"
    }

    fun formatDurationRemaining(remainingMs: Long): String {
        if (remainingMs <= 0L) return "Expired"
        val totalSeconds = (remainingMs + 999L) / 1000L
        val days = totalSeconds / 86_400L
        val hours = (totalSeconds % 86_400L) / 3_600L
        val minutes = (totalSeconds % 3_600L) / 60L
        val seconds = totalSeconds % 60L
        return when {
            days > 0L -> "${days}d ${hours}h"
            hours > 0L -> "${hours}h ${minutes}m"
            minutes > 0L -> "${minutes}m ${seconds}s"
            else -> "${seconds}s"
        }
    }
}
