package com.example.domain

import com.example.data.db.DistributionEntity
import com.example.data.db.ParticipantEntity

/**
 * Who a slot belongs to, decided the same way everywhere.
 *
 * Online rooms: the server records which phone claimed each slot (`ownedByMe`). Names are only
 * labels, so two people called "Ali", or someone with no name set, can never be mixed up.
 * Local rooms live on one phone that manages everyone, so the profile name picks out "you".
 */
object Ownership {

    /** The reader's own slot (not a guest they claimed for). */
    fun isSelf(p: ParticipantEntity, room: DistributionEntity?, profileName: String): Boolean =
        if (room?.isOnline == true) p.ownedByMe && !p.isGuestEntry
        else !p.isGuestEntry && profileName.isNotBlank() && p.name.trim().equals(profileName.trim(), ignoreCase = true)

    /** A guest (e.g. Grandma) that this reader claimed for. */
    fun isMyGuest(p: ParticipantEntity, room: DistributionEntity?, profileName: String): Boolean =
        if (room?.isOnline == true) p.ownedByMe && p.isGuestEntry
        else p.isGuestEntry && profileName.isNotBlank() &&
            p.addedByProfileName.trim().equals(profileName.trim(), ignoreCase = true)

    /** Slots this reader is responsible for: their own plus guests they claimed for. */
    fun isMine(p: ParticipantEntity, room: DistributionEntity?, profileName: String): Boolean =
        isSelf(p, room, profileName) || isMyGuest(p, room, profileName)

    /**
     * Who may tick a slot. Online: only its owner (the server enforces the same rule).
     * Local rooms: the phone holds everyone's list, so any slot can be ticked.
     */
    fun canTick(p: ParticipantEntity, room: DistributionEntity?): Boolean =
        room?.isOnline != true || p.ownedByMe
}
