package dev.slne.surf.core.api.clan.clan

import kotlinx.serialization.Serializable

/**
 * Represents the result of attempting to create a clan.
 *
 * This sealed interface provides various outcomes when trying to create a new clan,
 * including validation failures and conflicts with existing clans.
 *
 * @see dev.slne.surf.core.api.clan.SurfClanApi.createClan
 */
@Serializable
public sealed interface ClanCreationResult {
    /**
     * Indicates that the clan name or tag failed validation.
     *
     * @property reason the specific validation failure
     */
    @Serializable
    public data class InvalidTagOrName(val reason: ClanValidationResult) : ClanCreationResult

    /**
     * Indicates that the clan could not be created because the owner is already
     * a member of another clan.
     */
    @Serializable
    public data object OwnerIsAlreadyInClan : ClanCreationResult

    /**
     * Indicates that a clan with the same name and tag already exists.
     */
    @Serializable
    public data object ClanAlreadyExists : ClanCreationResult

    /**
     * Indicates that a clan with the same tag already exists.
     */
    @Serializable
    public data object ClanTagAlreadyExists : ClanCreationResult

    /**
     * Indicates that a clan with the same name already exists.
     */
    @Serializable
    public data object ClanNameAlreadyExists : ClanCreationResult

    /**
     * Indicates that the clan was successfully created.
     *
     * @property clan the newly created clan
     */
    @Serializable
    public data class Success(val clan: Clan) : ClanCreationResult
}