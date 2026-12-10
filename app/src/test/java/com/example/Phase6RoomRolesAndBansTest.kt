package com.example

import com.example.data.LiveRoom
import com.example.data.live.RoomAdminPermissions
import com.example.data.live.RoomBanDuration
import com.example.data.live.RoomBanRecord
import com.example.data.live.RoomPermissionAction
import com.example.data.live.RoomPermissionEngine
import com.example.data.live.RoomRole
import com.example.data.live.RoomRoleAssignment
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class Phase6RoomRolesAndBansTest {

    private val ownerUid = "uid_owner_01"
    private val adminUid = "uid_admin_01"
    private val admin2Uid = "uid_admin_02"
    private val modUid = "uid_mod_01"
    private val regularUid = "uid_regular_01"

    private val baseRoom = LiveRoom(
        id = "room_phase6_01",
        hostUid = ownerUid,
        hostName = "Owner Host",
        title = "Phase 6 Test Room",
        roomType = "voice_party",
        seatCount = 9,
        status = "live"
    )

    @Test
    fun roleResolution_supportsOwnerAdminModeratorRegularAndLegacyFallback() {
        val assignments = listOf(
            RoomRoleAssignment(
                id = adminUid,
                roomId = baseRoom.id,
                targetUid = adminUid,
                displayName = "Admin A",
                role = RoomRole.ADMIN.wireValue,
                assignedByUid = ownerUid
            ),
            RoomRoleAssignment(
                id = modUid,
                roomId = baseRoom.id,
                targetUid = modUid,
                displayName = "Mod M",
                role = RoomRole.MODERATOR.wireValue,
                assignedByUid = ownerUid,
                canRemoveUsers = false,
                canManageSeatRequests = false
            )
        )

        assertEquals(RoomRole.OWNER, RoomPermissionEngine.resolveRole(baseRoom, ownerUid, assignments))
        assertEquals(RoomRole.ADMIN, RoomPermissionEngine.resolveRole(baseRoom, adminUid, assignments))
        assertEquals(RoomRole.MODERATOR, RoomPermissionEngine.resolveRole(baseRoom, modUid, assignments))
        assertEquals(RoomRole.REGULAR_USER, RoomPermissionEngine.resolveRole(baseRoom, regularUid, assignments))
        assertEquals(RoomRole.REGULAR_USER, RoomPermissionEngine.resolveRole(baseRoom, "", assignments))

        // Legacy fallback when room.moderatorUids contains UID without a role document yet
        val legacyRoom = baseRoom.copy(moderatorUids = listOf("uid_legacy_mod"))
        assertEquals(RoomRole.MODERATOR, RoomPermissionEngine.resolveRole(legacyRoom, "uid_legacy_mod", assignments))
    }

    @Test
    fun ownerHasFullPermissionsAcrossEveryAction() {
        val ownerPerms = RoomPermissionEngine.resolvePermissions(baseRoom, ownerUid, emptyList())
        for (action in RoomPermissionAction.entries) {
            assertTrue(
                "Owner should be allowed to perform $action",
                RoomPermissionEngine.canPerform(
                    action = action,
                    actorRole = RoomRole.OWNER,
                    actorPermissions = ownerPerms,
                    targetRole = RoomRole.REGULAR_USER
                )
            )
        }
        // Owner can also mute/kick/ban an Admin or Moderator
        assertTrue(RoomPermissionEngine.canPerform(RoomPermissionAction.KICK_USER, RoomRole.OWNER, ownerPerms, RoomRole.ADMIN))
        assertTrue(RoomPermissionEngine.canPerform(RoomPermissionAction.LIFETIME_BAN_USER, RoomRole.OWNER, ownerPerms, RoomRole.ADMIN))
        assertTrue(RoomPermissionEngine.canPerform(RoomPermissionAction.UNBAN_LIFETIME_USER, RoomRole.OWNER, ownerPerms, RoomRole.REGULAR_USER))
    }

    @Test
    fun configurableAdminPermissions_dynamicallyEnableAndDisableCapabilities() {
        val fullAdmin = RoomAdminPermissions(
            canMuteUsers = true,
            canModerateChat = true,
            canRemoveUsers = true,
            canManageSeatRequests = true,
            canManageAnnouncements = true
        )
        val restrictedAdmin = RoomAdminPermissions(
            canMuteUsers = false,
            canModerateChat = false,
            canRemoveUsers = false,
            canManageSeatRequests = false,
            canManageAnnouncements = false
        )

        // Configurable actions follow toggles strictly
        assertTrue(RoomPermissionEngine.canPerform(RoomPermissionAction.MUTE_OR_UNMUTE_USERS, RoomRole.ADMIN, fullAdmin, RoomRole.REGULAR_USER))
        assertFalse(RoomPermissionEngine.canPerform(RoomPermissionAction.MUTE_OR_UNMUTE_USERS, RoomRole.ADMIN, restrictedAdmin, RoomRole.REGULAR_USER))

        assertTrue(RoomPermissionEngine.canPerform(RoomPermissionAction.DELETE_CHAT_MESSAGE, RoomRole.ADMIN, fullAdmin, RoomRole.REGULAR_USER))
        assertTrue(RoomPermissionEngine.canPerform(RoomPermissionAction.CLEAR_ROOM_CHAT, RoomRole.ADMIN, fullAdmin))
        assertFalse(RoomPermissionEngine.canPerform(RoomPermissionAction.DELETE_CHAT_MESSAGE, RoomRole.ADMIN, restrictedAdmin, RoomRole.REGULAR_USER))
        assertFalse(RoomPermissionEngine.canPerform(RoomPermissionAction.CLEAR_ROOM_CHAT, RoomRole.ADMIN, restrictedAdmin))

        assertTrue(RoomPermissionEngine.canPerform(RoomPermissionAction.KICK_USER, RoomRole.ADMIN, fullAdmin, RoomRole.REGULAR_USER))
        assertTrue(RoomPermissionEngine.canPerform(RoomPermissionAction.TEMP_BAN_USER, RoomRole.ADMIN, fullAdmin, RoomRole.REGULAR_USER))
        assertTrue(RoomPermissionEngine.canPerform(RoomPermissionAction.UNBAN_TEMP_USER, RoomRole.ADMIN, fullAdmin, RoomRole.REGULAR_USER))
        assertFalse(RoomPermissionEngine.canPerform(RoomPermissionAction.KICK_USER, RoomRole.ADMIN, restrictedAdmin, RoomRole.REGULAR_USER))
        assertFalse(RoomPermissionEngine.canPerform(RoomPermissionAction.TEMP_BAN_USER, RoomRole.ADMIN, restrictedAdmin, RoomRole.REGULAR_USER))

        assertTrue(RoomPermissionEngine.canPerform(RoomPermissionAction.MANAGE_SEAT_REQUESTS, RoomRole.ADMIN, fullAdmin))
        assertTrue(RoomPermissionEngine.canPerform(RoomPermissionAction.MANAGE_SEAT_INVITATIONS, RoomRole.ADMIN, fullAdmin))
        assertFalse(RoomPermissionEngine.canPerform(RoomPermissionAction.MANAGE_SEAT_REQUESTS, RoomRole.ADMIN, restrictedAdmin))
        assertFalse(RoomPermissionEngine.canPerform(RoomPermissionAction.MANAGE_SEAT_INVITATIONS, RoomRole.ADMIN, restrictedAdmin))

        assertTrue(RoomPermissionEngine.canPerform(RoomPermissionAction.MANAGE_ANNOUNCEMENTS, RoomRole.ADMIN, fullAdmin))
        assertFalse(RoomPermissionEngine.canPerform(RoomPermissionAction.MANAGE_ANNOUNCEMENTS, RoomRole.ADMIN, restrictedAdmin))

        // Owner-exclusive powers are NEVER granted to Admins even with all toggles enabled
        assertFalse(RoomPermissionEngine.canPerform(RoomPermissionAction.ASSIGN_ADMINS, RoomRole.ADMIN, fullAdmin))
        assertFalse(RoomPermissionEngine.canPerform(RoomPermissionAction.REMOVE_ADMINS, RoomRole.ADMIN, fullAdmin))
        assertFalse(RoomPermissionEngine.canPerform(RoomPermissionAction.LIFETIME_BAN_USER, RoomRole.ADMIN, fullAdmin, RoomRole.REGULAR_USER))
        assertFalse(RoomPermissionEngine.canPerform(RoomPermissionAction.UNBAN_LIFETIME_USER, RoomRole.ADMIN, fullAdmin, RoomRole.REGULAR_USER))
        assertFalse(RoomPermissionEngine.canPerform(RoomPermissionAction.MANAGE_AUDIO_SEATS, RoomRole.ADMIN, fullAdmin))
    }

    @Test
    fun moderatorAndRegularUserBoundaries_andRankHierarchyProtection() {
        val modPerms = RoomAdminPermissions.defaultForRole(RoomRole.MODERATOR)
        val regularPerms = RoomAdminPermissions.defaultForRole(RoomRole.REGULAR_USER)
        val adminPerms = RoomAdminPermissions.defaultForRole(RoomRole.ADMIN)

        // Moderator can mute/moderate regular users, but CANNOT kick, ban, manage seats, or announcements
        assertTrue(RoomPermissionEngine.canPerform(RoomPermissionAction.MUTE_OR_UNMUTE_USERS, RoomRole.MODERATOR, modPerms, RoomRole.REGULAR_USER))
        assertTrue(RoomPermissionEngine.canPerform(RoomPermissionAction.DELETE_CHAT_MESSAGE, RoomRole.MODERATOR, modPerms, RoomRole.REGULAR_USER))
        assertFalse(RoomPermissionEngine.canPerform(RoomPermissionAction.KICK_USER, RoomRole.MODERATOR, modPerms, RoomRole.REGULAR_USER))
        assertFalse(RoomPermissionEngine.canPerform(RoomPermissionAction.TEMP_BAN_USER, RoomRole.MODERATOR, modPerms, RoomRole.REGULAR_USER))
        assertFalse(RoomPermissionEngine.canPerform(RoomPermissionAction.LIFETIME_BAN_USER, RoomRole.MODERATOR, modPerms, RoomRole.REGULAR_USER))
        assertFalse(RoomPermissionEngine.canPerform(RoomPermissionAction.MANAGE_SEAT_REQUESTS, RoomRole.MODERATOR, modPerms))
        assertFalse(RoomPermissionEngine.canPerform(RoomPermissionAction.MANAGE_ANNOUNCEMENTS, RoomRole.MODERATOR, modPerms))

        // Regular user cannot perform ANY moderation or admin action
        for (action in RoomPermissionAction.entries) {
            assertFalse(
                "Regular user must NOT be able to perform $action",
                RoomPermissionEngine.canPerform(action, RoomRole.REGULAR_USER, regularPerms, RoomRole.REGULAR_USER)
            )
        }

        // Strict rank hierarchy protection:
        // - Nobody can mute/kick/ban the Owner
        assertFalse(RoomPermissionEngine.canPerform(RoomPermissionAction.MUTE_OR_UNMUTE_USERS, RoomRole.ADMIN, adminPerms, RoomRole.OWNER))
        assertFalse(RoomPermissionEngine.canPerform(RoomPermissionAction.KICK_USER, RoomRole.ADMIN, adminPerms, RoomRole.OWNER))
        assertFalse(RoomPermissionEngine.canPerform(RoomPermissionAction.TEMP_BAN_USER, RoomRole.ADMIN, adminPerms, RoomRole.OWNER))
        // - Admin cannot mute/kick/ban another Admin (equal rank)
        assertFalse(RoomPermissionEngine.canPerform(RoomPermissionAction.MUTE_OR_UNMUTE_USERS, RoomRole.ADMIN, adminPerms, RoomRole.ADMIN))
        assertFalse(RoomPermissionEngine.canPerform(RoomPermissionAction.KICK_USER, RoomRole.ADMIN, adminPerms, RoomRole.ADMIN))
        assertFalse(RoomPermissionEngine.canPerform(RoomPermissionAction.TEMP_BAN_USER, RoomRole.ADMIN, adminPerms, RoomRole.ADMIN))
        // - Admin CAN mute/kick/temp-ban a Moderator or Regular User (strictly lower rank)
        assertTrue(RoomPermissionEngine.canPerform(RoomPermissionAction.TEMP_BAN_USER, RoomRole.ADMIN, adminPerms, RoomRole.MODERATOR))
        // - Moderator cannot mute an Admin or another Moderator
        assertFalse(RoomPermissionEngine.canPerform(RoomPermissionAction.MUTE_OR_UNMUTE_USERS, RoomRole.MODERATOR, modPerms, RoomRole.ADMIN))
        assertFalse(RoomPermissionEngine.canPerform(RoomPermissionAction.MUTE_OR_UNMUTE_USERS, RoomRole.MODERATOR, modPerms, RoomRole.MODERATOR))
    }

    @Test
    fun allFiveBanDurations_temporaryAutoExpiry_andLifetimePersistence() {
        val now = 1_750_000_000_000L

        assertEquals(now + 60_000L, RoomPermissionEngine.computeBanExpiryMillis(RoomBanDuration.ONE_MINUTE, now))
        assertEquals(now + 3_600_000L, RoomPermissionEngine.computeBanExpiryMillis(RoomBanDuration.ONE_HOUR, now))
        assertEquals(now + 86_400_000L, RoomPermissionEngine.computeBanExpiryMillis(RoomBanDuration.ONE_DAY, now))
        assertEquals(now + 604_800_000L, RoomPermissionEngine.computeBanExpiryMillis(RoomBanDuration.SEVEN_DAYS, now))
        assertEquals(0L, RoomPermissionEngine.computeBanExpiryMillis(RoomBanDuration.LIFETIME, now))

        // Temporary 1-minute ban: active before expiry, auto-expired at/after expiry
        val oneMinBan = RoomBanRecord(
            id = regularUid,
            roomId = baseRoom.id,
            targetUid = regularUid,
            targetName = "Regular User",
            bannedByUid = adminUid,
            bannedByRole = RoomRole.ADMIN.wireValue,
            durationKey = RoomBanDuration.ONE_MINUTE.key,
            lifetime = false,
            reason = "Spamming chat",
            bannedAtMillis = now,
            expiresAtMillis = RoomPermissionEngine.computeBanExpiryMillis(RoomBanDuration.ONE_MINUTE, now)
        )
        assertTrue(RoomPermissionEngine.isUserActivelyBanned(baseRoom, regularUid, oneMinBan, now + 30_000L))
        assertFalse(RoomPermissionEngine.isUserActivelyBanned(baseRoom, regularUid, oneMinBan, now + 60_000L))
        assertFalse(RoomPermissionEngine.isUserActivelyBanned(baseRoom, regularUid, oneMinBan, now + 61_000L))
        assertTrue(RoomPermissionEngine.formatBanNotice(oneMinBan, now + 30_000L).contains("30s"))

        // Lifetime ban: remains active even 10 years later, until owner deletes it (banRecord == null)
        val lifetimeBan = RoomBanRecord(
            id = regularUid,
            roomId = baseRoom.id,
            targetUid = regularUid,
            targetName = "Regular User",
            bannedByUid = ownerUid,
            bannedByRole = RoomRole.OWNER.wireValue,
            durationKey = RoomBanDuration.LIFETIME.key,
            lifetime = true,
            reason = "Repeated harassment",
            bannedAtMillis = now,
            expiresAtMillis = 0L
        )
        val tenYearsLater = now + (10L * 365L * 86_400_000L)
        assertTrue(lifetimeBan.isPermanent())
        assertTrue(RoomPermissionEngine.isUserActivelyBanned(baseRoom, regularUid, lifetimeBan, tenYearsLater))
        assertTrue(RoomPermissionEngine.formatBanNotice(lifetimeBan, tenYearsLater).contains("permanently banned"))
        // Once owner removes the ban record -> user can re-enter
        assertFalse(RoomPermissionEngine.isUserActivelyBanned(baseRoom, regularUid, null, tenYearsLater))
        // Room Owner is never blocked from their own room
        assertFalse(RoomPermissionEngine.isUserActivelyBanned(baseRoom, ownerUid, lifetimeBan, now))
    }

    @Test
    fun durationFormatting_formatsDaysHoursMinutesSeconds() {
        assertEquals("Expired", RoomPermissionEngine.formatDurationRemaining(0L))
        assertEquals("45s", RoomPermissionEngine.formatDurationRemaining(45_000L))
        assertEquals("5m 10s", RoomPermissionEngine.formatDurationRemaining(310_000L))
        assertEquals("2h 30m", RoomPermissionEngine.formatDurationRemaining(9_000_000L))
        assertEquals("7d 0h", RoomPermissionEngine.formatDurationRemaining(604_800_000L))
    }
}
