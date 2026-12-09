package eu.studio742.imago.core.data

/** The table of version 13, as Room writes it; the same statement on both apps. */
const val ASSET_LOCATIONS_SQL =
    "CREATE TABLE IF NOT EXISTS `asset_locations` (`libraryKey` TEXT NOT NULL, `assetId` TEXT NOT NULL, " +
        "`checksum` TEXT NOT NULL, `latitude` REAL, `longitude` REAL, PRIMARY KEY(`libraryKey`, `assetId`))"

/** What version 14 adds, as Room writes it: the archive. */
val ARCHIVE_SQL = listOf(
    "ALTER TABLE `assets` ADD COLUMN `isArchived` INTEGER NOT NULL DEFAULT 0",
    "CREATE TABLE IF NOT EXISTS `archived_assets` (`libraryKey` TEXT NOT NULL, `assetId` TEXT NOT NULL, PRIMARY KEY(`libraryKey`, `assetId`))",
)

/**
 * Version 15: the stack a cover holds, and the photos under each cover. The months are forgotten so
 * that each one is asked for again once, now with its stacks: the sync only goes back to a month
 * whose count changed, and adding the columns changes no count.
 */
val STACK_SQL = listOf(
    "ALTER TABLE `assets` ADD COLUMN `stackId` TEXT",
    "ALTER TABLE `assets` ADD COLUMN `stackCount` INTEGER",
    "DELETE FROM `catalog_months`",
    "CREATE TABLE IF NOT EXISTS `stack_members` (`libraryKey` TEXT NOT NULL, `assetId` TEXT NOT NULL, `stackId` TEXT NOT NULL, `primaryAssetId` TEXT NOT NULL, PRIMARY KEY(`libraryKey`, `assetId`))",
    "CREATE INDEX IF NOT EXISTS `index_stack_members_libraryKey_stackId` ON `stack_members` (`libraryKey`, `stackId`)",
)

/**
 * Version 16: the name and moment of each photo of a server's stacks, and the stacks as the unified
 * library shows them — a phone stack and a server stack that share photos are one stack there.
 */
val UNIFIED_STACKS_SQL = listOf(
    "ALTER TABLE `stack_members` ADD COLUMN `originalFileName` TEXT",
    "ALTER TABLE `stack_members` ADD COLUMN `fileCreatedAt` TEXT",
    "CREATE TABLE IF NOT EXISTS `unified_stacks` (`serverKey` TEXT NOT NULL, `libraryKey` TEXT NOT NULL, `assetId` TEXT NOT NULL, `groupId` TEXT NOT NULL, `isCover` INTEGER NOT NULL, `groupSize` INTEGER NOT NULL, `deviceAssetId` TEXT, `serverAssetId` TEXT, PRIMARY KEY(`serverKey`, `libraryKey`, `assetId`))",
)

/** Version 17: the person's heart and last use on the app's presets, which sync like their own recipes. */
const val BUILT_IN_RECIPE_MARKS_SQL =
    "CREATE TABLE IF NOT EXISTS `built_in_recipe_marks` (`id` TEXT NOT NULL, `isFavorite` INTEGER NOT NULL, " +
        "`usedAt` TEXT, `updatedAt` TEXT NOT NULL, `remoteRevision` INTEGER, `editedAt` TEXT NOT NULL DEFAULT '', " +
        "`editedByDevice` TEXT, `deletedAt` TEXT, `dirty` INTEGER NOT NULL DEFAULT 0, PRIMARY KEY(`id`))"

/**
 * Version 18: which parts of a saved recipe applying it writes, as their names separated by commas.
 * Null in the recipes saved before, which keep applying everything but the geometry.
 */
const val SAVED_RECIPE_PARTS_SQL = "ALTER TABLE `saved_recipes` ADD COLUMN `parts` TEXT"

/** Version 19: the albums of this device left out of "All", "On this day" and the unified library. */
const val HIDDEN_FOLDERS_SQL =
    "CREATE TABLE IF NOT EXISTS `hidden_folders` (`libraryKey` TEXT NOT NULL, `folderId` TEXT NOT NULL, PRIMARY KEY(`libraryKey`, `folderId`))"

/** Version 20: which photos are in which of a server's albums, so an album opens from the catalogue. */
const val ALBUM_MEMBERS_SQL =
    "CREATE TABLE IF NOT EXISTS `album_members` (`libraryKey` TEXT NOT NULL, `albumId` TEXT NOT NULL, `assetId` TEXT NOT NULL, " +
        "`position` INTEGER NOT NULL, `refreshedAt` INTEGER NOT NULL, PRIMARY KEY(`libraryKey`, `albumId`, `assetId`))"

/**
 * Version 21: the movement of each Live Photo. The months are forgotten, as in version 15, so that
 * each one is read again once with the relation — and so that the hidden movements a search let in
 * before, which no month gives, are deleted with the month they fall in.
 */
val LIVE_PHOTO_SQL = listOf(
    "ALTER TABLE `assets` ADD COLUMN `livePhotoVideoId` TEXT",
    "ALTER TABLE `assets` ADD COLUMN `livePhotoKnown` INTEGER NOT NULL DEFAULT 0",
    "DELETE FROM `catalog_months`",
)

/** Version 23: the format a saved recipe was imported from. Null in everything made in IMAGO. */
const val SAVED_RECIPE_ORIGIN_SQL = "ALTER TABLE `saved_recipes` ADD COLUMN `origin` TEXT"

/** Version 25: the versions of each photo's edit, which sync by the original's SHA-1. */
const val RECIPE_VERSIONS_SQL =
    "CREATE TABLE IF NOT EXISTS `recipe_versions` (`contentSha1` TEXT NOT NULL, `id` TEXT NOT NULL, `name` TEXT, " +
        "`automatic` INTEGER NOT NULL, `reason` TEXT, `recipeJson` TEXT NOT NULL, `createdAt` TEXT NOT NULL, " +
        "`remoteRevision` INTEGER, `editedAt` TEXT NOT NULL DEFAULT '', `editedByDevice` TEXT, `deletedAt` TEXT, " +
        "`dirty` INTEGER NOT NULL DEFAULT 0, PRIMARY KEY(`contentSha1`, `id`))"

/** Version 24: the step back from the last batch on each photo, kept on this device only. */
const val BATCH_STEPS_SQL =
    "CREATE TABLE IF NOT EXISTS `batch_steps` (`libraryKey` TEXT NOT NULL, `assetId` TEXT NOT NULL, `beforeJson` TEXT, " +
        "`afterJson` TEXT NOT NULL, `appliedAt` TEXT NOT NULL, PRIMARY KEY(`libraryKey`, `assetId`))"

/** Version 22: what a look inside each device photo found about its movement. */
const val LOCAL_MOTIONS_SQL =
    "CREATE TABLE IF NOT EXISTS `local_motions` (`libraryKey` TEXT NOT NULL, `assetId` TEXT NOT NULL, `identity` TEXT NOT NULL, " +
        "`movement` TEXT, PRIMARY KEY(`libraryKey`, `assetId`))"

/** The index of version 12, as Room names it; the same statement on both apps. */
const val UNIFIED_INDEX_SQL =
    "CREATE INDEX IF NOT EXISTS index_assets_libraryKey_originalFileName ON assets (libraryKey, originalFileName)"
