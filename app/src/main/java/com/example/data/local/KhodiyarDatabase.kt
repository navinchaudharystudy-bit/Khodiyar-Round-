package com.example.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

@Database(
    entities = [
        EmployeeEntity::class,
        AttendanceEntity::class,
        DailyDiaryEntity::class,
        DigitalDiaryEntity::class,
        PatrolSessionEntity::class,
        WildlifeSightingEntity::class,
        WaterPointEntity::class,
        WaterInspectionEntity::class,
        NakaRecordEntity::class,
        IncidentEntity::class,
        SosAlertEntity::class,
        ForestTaskEntity::class,
        ForestDocumentEntity::class,
        VaultFolderEntity::class,
        MapFolderEntity::class,
        MapLayerEntity::class,
        FieldNotificationEntity::class,
        AuditLogEntity::class,
        BeatBoundaryEntity::class,
        LionProfileEntity::class,
        LionSightingEntity::class,
        LionPendingAiEntity::class,
        StaffGpsLocationEntity::class,
        StaffGpsStatusEntity::class,
        GpsDailyReportEntity::class,
        HierarchyNodeEntity::class,
        ForestTreeNodeEntity::class,
        FloraResearchProfileEntity::class,
        FloraPhotoEntity::class,
        FloraFieldObservationEntity::class
    ],
    version = 18,
    exportSchema = false
)
abstract class KhodiyarDatabase : RoomDatabase() {
    abstract fun forestDao(): ForestDao
    abstract fun lionDao(): LionDao
    abstract fun staffGpsDao(): StaffGpsDao
    abstract fun hierarchyDao(): HierarchyDao
    abstract fun forestTreeDao(): ForestTreeDao
    abstract fun floraEncyclopediaDao(): FloraEncyclopediaDao

    companion object {
        @Volatile
        private var INSTANCE: KhodiyarDatabase? = null

        private val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `beat_boundaries` (
                        `id` TEXT NOT NULL,
                        `ownerUid` TEXT NOT NULL,
                        `beatName` TEXT NOT NULL,
                        `colorHex` TEXT NOT NULL,
                        `sourceType` TEXT NOT NULL,
                        `pointsJson` TEXT NOT NULL,
                        `updatedBy` TEXT NOT NULL,
                        `updatedAtMillis` INTEGER NOT NULL,
                        PRIMARY KEY(`id`)
                    )
                    """.trimIndent()
                )
            }
        }

        private val MIGRATION_2_3 = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                val alterStatements = listOf(
                    "ALTER TABLE `wildlife_sightings` ADD COLUMN `entryCategory` TEXT NOT NULL DEFAULT 'ANIMALS'",
                    "ALTER TABLE `wildlife_sightings` ADD COLUMN `scientificName` TEXT NOT NULL DEFAULT ''",
                    "ALTER TABLE `wildlife_sightings` ADD COLUMN `leavesDesc` TEXT NOT NULL DEFAULT ''",
                    "ALTER TABLE `wildlife_sightings` ADD COLUMN `trunkBarkDesc` TEXT NOT NULL DEFAULT ''",
                    "ALTER TABLE `wildlife_sightings` ADD COLUMN `flowerDesc` TEXT NOT NULL DEFAULT ''",
                    "ALTER TABLE `wildlife_sightings` ADD COLUMN `fruitSeedDesc` TEXT NOT NULL DEFAULT ''",
                    "ALTER TABLE `wildlife_sightings` ADD COLUMN `floweringMonths` TEXT NOT NULL DEFAULT ''",
                    "ALTER TABLE `wildlife_sightings` ADD COLUMN `fruitingMonths` TEXT NOT NULL DEFAULT ''",
                    "ALTER TABLE `wildlife_sightings` ADD COLUMN `medicinalValue` TEXT NOT NULL DEFAULT ''",
                    "ALTER TABLE `wildlife_sightings` ADD COLUMN `wildlifeUse` TEXT NOT NULL DEFAULT ''",
                    "ALTER TABLE `wildlife_sightings` ADD COLUMN `conservationStatus` TEXT NOT NULL DEFAULT ''",
                    "ALTER TABLE `wildlife_sightings` ADD COLUMN `leafPhotoPath` TEXT NOT NULL DEFAULT ''",
                    "ALTER TABLE `wildlife_sightings` ADD COLUMN `trunkPhotoPath` TEXT NOT NULL DEFAULT ''",
                    "ALTER TABLE `wildlife_sightings` ADD COLUMN `flowerPhotoPath` TEXT NOT NULL DEFAULT ''",
                    "ALTER TABLE `wildlife_sightings` ADD COLUMN `fruitPhotoPath` TEXT NOT NULL DEFAULT ''",
                    "ALTER TABLE `wildlife_sightings` ADD COLUMN `estimatedAge` TEXT NOT NULL DEFAULT ''",
                    "ALTER TABLE `wildlife_sightings` ADD COLUMN `physicalCondition` TEXT NOT NULL DEFAULT ''",
                    "ALTER TABLE `wildlife_sightings` ADD COLUMN `habitat` TEXT NOT NULL DEFAULT ''",
                    "ALTER TABLE `wildlife_sightings` ADD COLUMN `indirectSigns` TEXT NOT NULL DEFAULT ''"
                )
                alterStatements.forEach { sql -> db.execSQL(sql) }
            }
        }

        private val MIGRATION_3_4 = object : Migration(3, 4) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `lion_profiles` (
                        `id` TEXT NOT NULL,
                        `ownerUid` TEXT NOT NULL,
                        `localName` TEXT NOT NULL,
                        `prideId` TEXT NOT NULL,
                        `sex` TEXT NOT NULL,
                        `estimatedAge` TEXT NOT NULL,
                        `leftEarNotchMap` TEXT NOT NULL,
                        `rightEarNotchMap` TEXT NOT NULL,
                        `whiskerLeftRowA` INTEGER NOT NULL,
                        `whiskerLeftRowB` INTEGER NOT NULL,
                        `whiskerRightRowA` INTEGER NOT NULL,
                        `whiskerRightRowB` INTEGER NOT NULL,
                        `whiskerNotes` TEXT NOT NULL,
                        `scarsDesc` TEXT NOT NULL,
                        `maneDesc` TEXT NOT NULL,
                        `tailTuftDesc` TEXT NOT NULL,
                        `radioCollarId` TEXT NOT NULL,
                        `collarBatteryPercent` INTEGER NOT NULL,
                        `healthStatus` TEXT NOT NULL,
                        `parentIdsCsv` TEXT NOT NULL,
                        `cubIdsCsv` TEXT NOT NULL,
                        `associatedIdsCsv` TEXT NOT NULL,
                        `coreTerritory` TEXT NOT NULL,
                        `frontPhotoPath` TEXT NOT NULL,
                        `leftPhotoPath` TEXT NOT NULL,
                        `rightPhotoPath` TEXT NOT NULL,
                        `whiskerPhotoPath` TEXT NOT NULL,
                        `scarPhotoPath` TEXT NOT NULL,
                        `fullBodyPhotoPath` TEXT NOT NULL,
                        `notes` TEXT NOT NULL,
                        `updatedAtMillis` INTEGER NOT NULL,
                        PRIMARY KEY(`id`)
                    )
                    """.trimIndent()
                )
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `lion_sightings` (
                        `id` TEXT NOT NULL,
                        `ownerUid` TEXT NOT NULL,
                        `lionId` TEXT NOT NULL,
                        `date` TEXT NOT NULL,
                        `time` TEXT NOT NULL,
                        `beat` TEXT NOT NULL,
                        `latitude` REAL NOT NULL,
                        `longitude` REAL NOT NULL,
                        `photoPath` TEXT NOT NULL,
                        `behaviour` TEXT NOT NULL,
                        `predationType` TEXT NOT NULL,
                        `predationNotes` TEXT NOT NULL,
                        `coSightedLionIdsCsv` TEXT NOT NULL,
                        `isRevenueAlert` INTEGER NOT NULL,
                        `revenueAlertMessage` TEXT NOT NULL,
                        `healthAtSighting` TEXT NOT NULL,
                        `vetAlertFlag` INTEGER NOT NULL,
                        `aiMatchScore` INTEGER NOT NULL,
                        `aiMatchReasons` TEXT NOT NULL,
                        `observerName` TEXT NOT NULL,
                        `notes` TEXT NOT NULL,
                        `createdAtMillis` INTEGER NOT NULL,
                        PRIMARY KEY(`id`)
                    )
                    """.trimIndent()
                )
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `lion_pending_ai` (
                        `id` TEXT NOT NULL,
                        `ownerUid` TEXT NOT NULL,
                        `photoPath` TEXT NOT NULL,
                        `latitude` REAL NOT NULL,
                        `longitude` REAL NOT NULL,
                        `beat` TEXT NOT NULL,
                        `notes` TEXT NOT NULL,
                        `brightness` REAL NOT NULL,
                        `contrast` REAL NOT NULL,
                        `status` TEXT NOT NULL,
                        `errorMessage` TEXT NOT NULL,
                        `createdAtMillis` INTEGER NOT NULL,
                        PRIMARY KEY(`id`)
                    )
                    """.trimIndent()
                )
            }
        }

        private val MIGRATION_4_5 = object : Migration(4, 5) {
            override fun migrate(db: SupportSQLiteDatabase) {
                val alters = listOf(
                    "ALTER TABLE `employees` ADD COLUMN `designation` TEXT NOT NULL DEFAULT ''",
                    "ALTER TABLE `employees` ADD COLUMN `assignedBeat` TEXT NOT NULL DEFAULT ''",
                    "ALTER TABLE `employees` ADD COLUMN `employeeCode` TEXT NOT NULL DEFAULT ''",
                    "ALTER TABLE `employees` ADD COLUMN `currentBeatJoinDate` TEXT NOT NULL DEFAULT ''",
                    "ALTER TABLE `employees` ADD COLUMN `retirementDate` TEXT NOT NULL DEFAULT ''",
                    "ALTER TABLE `employees` ADD COLUMN `bloodGroup` TEXT NOT NULL DEFAULT ''",
                    "ALTER TABLE `employees` ADD COLUMN `emergencyContactName` TEXT NOT NULL DEFAULT ''",
                    "ALTER TABLE `employees` ADD COLUMN `emergencyContactPhone` TEXT NOT NULL DEFAULT ''",
                    "ALTER TABLE `employees` ADD COLUMN `dailyWageRate` REAL NOT NULL DEFAULT 0.0",
                    "ALTER TABLE `employees` ADD COLUMN `customDuties` TEXT NOT NULL DEFAULT ''"
                )
                alters.forEach { sql -> db.execSQL(sql) }
            }
        }

        private val MIGRATION_5_6 = object : Migration(5, 6) {
            override fun migrate(db: SupportSQLiteDatabase) {
                val alters = listOf(
                    "ALTER TABLE `patrols` ADD COLUMN `role` TEXT NOT NULL DEFAULT ''",
                    "ALTER TABLE `patrols` ADD COLUMN `totalDurationMinutes` INTEGER NOT NULL DEFAULT 0",
                    "ALTER TABLE `patrols` ADD COLUMN `coveragePercent` REAL NOT NULL DEFAULT 0.0",
                    "ALTER TABLE `patrols` ADD COLUMN `integrityFlag` INTEGER NOT NULL DEFAULT 0",
                    "ALTER TABLE `patrols` ADD COLUMN `integrityReason` TEXT NOT NULL DEFAULT ''",
                    "ALTER TABLE `patrols` ADD COLUMN `smartDataJson` TEXT NOT NULL DEFAULT ''",
                    "ALTER TABLE `beat_boundaries` ADD COLUMN `layerKind` TEXT NOT NULL DEFAULT 'BEAT_BOUNDARY'",
                    "ALTER TABLE `beat_boundaries` ADD COLUMN `gridCellsJson` TEXT NOT NULL DEFAULT '[]'",
                    "ALTER TABLE `beat_boundaries` ADD COLUMN `multiPolygonsJson` TEXT NOT NULL DEFAULT '[]'",
                    "ALTER TABLE `beat_boundaries` ADD COLUMN `lineStringsJson` TEXT NOT NULL DEFAULT '[]'"
                )
                alters.forEach { sql -> db.execSQL(sql) }
            }
        }

        private val MIGRATION_6_7 = object : Migration(6, 7) {
            override fun migrate(db: SupportSQLiteDatabase) {
                val alters = listOf(
                    "ALTER TABLE `documents` ADD COLUMN `customCategory` TEXT NOT NULL DEFAULT ''",
                    "ALTER TABLE `documents` ADD COLUMN `beat` TEXT NOT NULL DEFAULT ''",
                    "ALTER TABLE `documents` ADD COLUMN `isPinned` INTEGER NOT NULL DEFAULT 0",
                    "ALTER TABLE `documents` ADD COLUMN `pdfName` TEXT NOT NULL DEFAULT ''",
                    "ALTER TABLE `documents` ADD COLUMN `pdfSizeBytes` INTEGER NOT NULL DEFAULT 0",
                    "ALTER TABLE `documents` ADD COLUMN `photoPathsJson` TEXT NOT NULL DEFAULT '[]'",
                    "ALTER TABLE `documents` ADD COLUMN `assetSummaryJson` TEXT NOT NULL DEFAULT ''"
                )
                alters.forEach { sql -> db.execSQL(sql) }
            }
        }

        private val MIGRATION_7_8 = object : Migration(7, 8) {
            override fun migrate(db: SupportSQLiteDatabase) {
                val alters = listOf(
                    "ALTER TABLE `wildlife_sightings` ADD COLUMN `englishName` TEXT NOT NULL DEFAULT ''",
                    "ALTER TABLE `wildlife_sightings` ADD COLUMN `fieldIdMarks` TEXT NOT NULL DEFAULT ''",
                    "ALTER TABLE `wildlife_sightings` ADD COLUMN `safetyBadge` TEXT NOT NULL DEFAULT 'COMMON'",
                    "ALTER TABLE `wildlife_sightings` ADD COLUMN `ecologicalUse` TEXT NOT NULL DEFAULT ''",
                    "ALTER TABLE `wildlife_sightings` ADD COLUMN `seasonality` TEXT NOT NULL DEFAULT ''",
                    "ALTER TABLE `wildlife_sightings` ADD COLUMN `verificationStatus` TEXT NOT NULL DEFAULT 'PENDING'",
                    "ALTER TABLE `wildlife_sightings` ADD COLUMN `verifiedBy` TEXT NOT NULL DEFAULT ''"
                )
                alters.forEach { sql -> db.execSQL(sql) }
            }
        }

        private val MIGRATION_8_9 = object : Migration(8, 9) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `staff_gps_locations` (
                        `uniqueLocationId` TEXT NOT NULL,
                        `ownerUid` TEXT NOT NULL,
                        `staffId` TEXT NOT NULL,
                        `staffName` TEXT NOT NULL,
                        `designation` TEXT NOT NULL,
                        `beatId` TEXT NOT NULL,
                        `deviceId` TEXT NOT NULL,
                        `latitude` REAL NOT NULL,
                        `longitude` REAL NOT NULL,
                        `accuracy` REAL NOT NULL,
                        `speed` REAL NOT NULL,
                        `heading` REAL NOT NULL,
                        `altitude` REAL NOT NULL,
                        `timestamp` INTEGER NOT NULL,
                        `batteryLevel` INTEGER NOT NULL,
                        `networkStatus` TEXT NOT NULL,
                        `syncStatus` TEXT NOT NULL,
                        `isDriftFiltered` INTEGER NOT NULL,
                        PRIMARY KEY(`uniqueLocationId`)
                    )
                    """.trimIndent()
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_staff_gps_locations_ownerUid_timestamp` ON `staff_gps_locations` (`ownerUid`, `timestamp`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_staff_gps_locations_staffId_timestamp` ON `staff_gps_locations` (`staffId`, `timestamp`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_staff_gps_locations_syncStatus` ON `staff_gps_locations` (`syncStatus`)")
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `staff_gps_status` (
                        `staffId` TEXT NOT NULL,
                        `ownerUid` TEXT NOT NULL,
                        `staffName` TEXT NOT NULL,
                        `designation` TEXT NOT NULL,
                        `beatId` TEXT NOT NULL,
                        `deviceId` TEXT NOT NULL,
                        `isTrackingActive` INTEGER NOT NULL,
                        `consentGiven` INTEGER NOT NULL,
                        `latitude` REAL NOT NULL,
                        `longitude` REAL NOT NULL,
                        `accuracy` REAL NOT NULL,
                        `speed` REAL NOT NULL,
                        `heading` REAL NOT NULL,
                        `altitude` REAL NOT NULL,
                        `lastLocationAt` INTEGER NOT NULL,
                        `lastSyncAt` INTEGER NOT NULL,
                        `batteryLevel` INTEGER NOT NULL,
                        `networkStatus` TEXT NOT NULL,
                        `permissionState` TEXT NOT NULL,
                        `routeColorHex` TEXT NOT NULL,
                        `updatedAtMillis` INTEGER NOT NULL,
                        PRIMARY KEY(`staffId`)
                    )
                    """.trimIndent()
                )
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `gps_daily_reports` (
                        `id` TEXT NOT NULL,
                        `ownerUid` TEXT NOT NULL,
                        `reportDate` TEXT NOT NULL,
                        `scope` TEXT NOT NULL,
                        `staffId` TEXT NOT NULL,
                        `staffName` TEXT NOT NULL,
                        `designation` TEXT NOT NULL,
                        `beatId` TEXT NOT NULL,
                        `startTimeMillis` INTEGER NOT NULL,
                        `endTimeMillis` INTEGER NOT NULL,
                        `totalRecords` INTEGER NOT NULL,
                        `validRecords` INTEGER NOT NULL,
                        `totalDistanceKm` REAL NOT NULL,
                        `movementDurationMinutes` INTEGER NOT NULL,
                        `trackedSpanMinutes` INTEGER NOT NULL,
                        `firstLat` REAL NOT NULL,
                        `firstLng` REAL NOT NULL,
                        `lastLat` REAL NOT NULL,
                        `lastLng` REAL NOT NULL,
                        `lastSyncAt` INTEGER NOT NULL,
                        `missingIntervalsCount` INTEGER NOT NULL,
                        `avgAccuracyMeters` REAL NOT NULL,
                        `offlineRecordsCount` INTEGER NOT NULL,
                        `stoppageCount` INTEGER NOT NULL,
                        `outOfBeatCount` INTEGER NOT NULL,
                        `generatedBy` TEXT NOT NULL,
                        `createdAtMillis` INTEGER NOT NULL,
                        `syncStatus` TEXT NOT NULL,
                        PRIMARY KEY(`id`)
                    )
                    """.trimIndent()
                )
            }
        }

        private val MIGRATION_9_10 = object : Migration(9, 10) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `hierarchy_nodes` (
                        `id` TEXT NOT NULL,
                        `ownerUid` TEXT NOT NULL,
                        `level` INTEGER NOT NULL,
                        `levelTitle` TEXT NOT NULL,
                        `positionTitle` TEXT NOT NULL,
                        `officerName` TEXT NOT NULL,
                        `areaOrOffice` TEXT NOT NULL,
                        `officeAddress` TEXT NOT NULL,
                        `mobileNumber` TEXT NOT NULL,
                        `email` TEXT NOT NULL,
                        `reportsToId` TEXT NOT NULL,
                        `chargeStatus` TEXT NOT NULL,
                        `beatFilterTag` TEXT NOT NULL,
                        `linkedEmployeeId` TEXT NOT NULL,
                        `sortOrder` INTEGER NOT NULL,
                        `isDefaultSeed` INTEGER NOT NULL,
                        `syncStatus` TEXT NOT NULL,
                        `updatedAtMillis` INTEGER NOT NULL,
                        PRIMARY KEY(`id`)
                    )
                    """.trimIndent()
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_hierarchy_nodes_level_sortOrder` ON `hierarchy_nodes` (`level`, `sortOrder`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_hierarchy_nodes_reportsToId` ON `hierarchy_nodes` (`reportsToId`)")
            }
        }

        private val MIGRATION_10_11 = object : Migration(10, 11) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `forest_tree_nodes` (
                        `id` TEXT NOT NULL,
                        `ownerUid` TEXT NOT NULL,
                        `parentId` TEXT NOT NULL,
                        `level` INTEGER NOT NULL,
                        `titleGu` TEXT NOT NULL,
                        `titleEn` TEXT NOT NULL,
                        `nameGu` TEXT NOT NULL,
                        `nameEn` TEXT NOT NULL,
                        `officeGu` TEXT NOT NULL,
                        `officeEn` TEXT NOT NULL,
                        `addressGu` TEXT NOT NULL,
                        `addressEn` TEXT NOT NULL,
                        `buckleId` TEXT NOT NULL,
                        `mobileNumber` TEXT NOT NULL,
                        `email` TEXT NOT NULL,
                        `joinDate` TEXT NOT NULL,
                        `postingDate` TEXT NOT NULL,
                        `retirementDate` TEXT NOT NULL,
                        `chargeStatus` TEXT NOT NULL,
                        `extraChargeNoteGu` TEXT NOT NULL,
                        `extraChargeNoteEn` TEXT NOT NULL,
                        `linkedEmployeeId` TEXT NOT NULL,
                        `sortOrder` INTEGER NOT NULL,
                        `isDefaultSeed` INTEGER NOT NULL,
                        `syncStatus` TEXT NOT NULL,
                        `updatedAtMillis` INTEGER NOT NULL,
                        PRIMARY KEY(`id`)
                    )
                    """.trimIndent()
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_forest_tree_nodes_parentId` ON `forest_tree_nodes` (`parentId`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_forest_tree_nodes_level_sortOrder` ON `forest_tree_nodes` (`level`, `sortOrder`)")
            }
        }

        private val MIGRATION_11_12 = object : Migration(11, 12) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "ALTER TABLE `forest_tree_nodes` ADD COLUMN `wing` TEXT NOT NULL DEFAULT 'WILDLIFE'"
                )
            }
        }

        private val MIGRATION_12_13 = object : Migration(12, 13) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `flora_profiles` (
                        `id` TEXT NOT NULL,
                        `ownerUid` TEXT NOT NULL,
                        `linkedSightingId` TEXT NOT NULL,
                        `speciesKey` TEXT NOT NULL,
                        `gujaratiName` TEXT NOT NULL,
                        `englishName` TEXT NOT NULL,
                        `scientificName` TEXT NOT NULL,
                        `localName` TEXT NOT NULL,
                        `hindiName` TEXT NOT NULL,
                        `sanskritName` TEXT NOT NULL,
                        `family` TEXT NOT NULL,
                        `genus` TEXT NOT NULL,
                        `speciesEpithet` TEXT NOT NULL,
                        `subspecies` TEXT NOT NULL,
                        `synonyms` TEXT NOT NULL,
                        `nativeStatus` TEXT NOT NULL,
                        `taxonomicClassification` TEXT NOT NULL,
                        `treeType` TEXT NOT NULL,
                        `heightRange` TEXT NOT NULL,
                        `trunkDiameter` TEXT NOT NULL,
                        `girth` TEXT NOT NULL,
                        `avgAge` TEXT NOT NULL,
                        `maxLifespan` TEXT NOT NULL,
                        `rootStructure` TEXT NOT NULL,
                        `trunkStructure` TEXT NOT NULL,
                        `barkDesc` TEXT NOT NULL,
                        `leafShape` TEXT NOT NULL,
                        `leafSize` TEXT NOT NULL,
                        `leafArrangement` TEXT NOT NULL,
                        `flowerStructure` TEXT NOT NULL,
                        `fruitStructure` TEXT NOT NULL,
                        `seedStructure` TEXT NOT NULL,
                        `growthRate` TEXT NOT NULL,
                        `indiaDistribution` TEXT NOT NULL,
                        `gujaratDistribution` TEXT NOT NULL,
                        `saurashtraDistribution` TEXT NOT NULL,
                        `girGirnarAvailability` TEXT NOT NULL,
                        `girGirnarLocalVerified` INTEGER NOT NULL,
                        `naturalHabitat` TEXT NOT NULL,
                        `forestType` TEXT NOT NULL,
                        `soilType` TEXT NOT NULL,
                        `soilPh` TEXT NOT NULL,
                        `rainfallReq` TEXT NOT NULL,
                        `tempTolerance` TEXT NOT NULL,
                        `altitudeRange` TEXT NOT NULL,
                        `waterReq` TEXT NOT NULL,
                        `droughtTolerance` TEXT NOT NULL,
                        `phenologyJson` TEXT NOT NULL,
                        `carbonSequestration` TEXT NOT NULL,
                        `erosionControl` TEXT NOT NULL,
                        `soilFertility` TEXT NOT NULL,
                        `pollinationValue` TEXT NOT NULL,
                        `beeImportance` TEXT NOT NULL,
                        `butterflyImportance` TEXT NOT NULL,
                        `birdUse` TEXT NOT NULL,
                        `mammalUse` TEXT NOT NULL,
                        `wildlifeRelations` TEXT NOT NULL,
                        `biodiversityRole` TEXT NOT NULL,
                        `ayurvedicUse` TEXT NOT NULL,
                        `traditionalUse` TEXT NOT NULL,
                        `leafUse` TEXT NOT NULL,
                        `barkUse` TEXT NOT NULL,
                        `rootUse` TEXT NOT NULL,
                        `flowerUse` TEXT NOT NULL,
                        `fruitSeedUse` TEXT NOT NULL,
                        `timberUse` TEXT NOT NULL,
                        `economicImportance` TEXT NOT NULL,
                        `medicinalReferences` TEXT NOT NULL,
                        `iucnStatus` TEXT NOT NULL,
                        `citesStatus` TEXT NOT NULL,
                        `rarityStatus` TEXT NOT NULL,
                        `endemicStatus` TEXT NOT NULL,
                        `mainThreats` TEXT NOT NULL,
                        `diseasesPests` TEXT NOT NULL,
                        `naturalRegeneration` TEXT NOT NULL,
                        `conservationMethods` TEXT NOT NULL,
                        `afforestationUse` TEXT NOT NULL,
                        `aiResearchJson` TEXT NOT NULL,
                        `researchLastUpdated` TEXT NOT NULL,
                        `researchVerifiedStatus` TEXT NOT NULL,
                        `researchVerifiedBy` TEXT NOT NULL,
                        `syncStatus` TEXT NOT NULL,
                        `createdAtMillis` INTEGER NOT NULL,
                        `updatedAtMillis` INTEGER NOT NULL,
                        PRIMARY KEY(`id`)
                    )
                    """.trimIndent()
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_flora_profiles_speciesKey` ON `flora_profiles` (`speciesKey`)")
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `flora_photos` (
                        `id` TEXT NOT NULL,
                        `ownerUid` TEXT NOT NULL,
                        `treeId` TEXT NOT NULL,
                        `photoCategory` TEXT NOT NULL,
                        `photoSourceType` TEXT NOT NULL,
                        `imagePath` TEXT NOT NULL,
                        `description` TEXT NOT NULL,
                        `uploaderName` TEXT NOT NULL,
                        `capturedDate` TEXT NOT NULL,
                        `latitude` REAL NOT NULL,
                        `longitude` REAL NOT NULL,
                        `sourceCredit` TEXT NOT NULL,
                        `syncStatus` TEXT NOT NULL,
                        `createdAtMillis` INTEGER NOT NULL,
                        `updatedAtMillis` INTEGER NOT NULL,
                        PRIMARY KEY(`id`)
                    )
                    """.trimIndent()
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_flora_photos_treeId` ON `flora_photos` (`treeId`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_flora_photos_photoCategory` ON `flora_photos` (`photoCategory`)")
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `flora_observations` (
                        `id` TEXT NOT NULL,
                        `ownerUid` TEXT NOT NULL,
                        `treeId` TEXT NOT NULL,
                        `latitude` REAL NOT NULL,
                        `longitude` REAL NOT NULL,
                        `date` TEXT NOT NULL,
                        `time` TEXT NOT NULL,
                        `beat` TEXT NOT NULL,
                        `observerName` TEXT NOT NULL,
                        `treeCount` INTEGER NOT NULL,
                        `treeCondition` TEXT NOT NULL,
                        `approxHeight` TEXT NOT NULL,
                        `girth` TEXT NOT NULL,
                        `photoPath` TEXT NOT NULL,
                        `locationDesc` TEXT NOT NULL,
                        `remarks` TEXT NOT NULL,
                        `syncStatus` TEXT NOT NULL,
                        `createdAtMillis` INTEGER NOT NULL,
                        `updatedAtMillis` INTEGER NOT NULL,
                        PRIMARY KEY(`id`)
                    )
                    """.trimIndent()
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_flora_observations_treeId` ON `flora_observations` (`treeId`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_flora_observations_beat` ON `flora_observations` (`beat`)")
            }
        }

        private val MIGRATION_13_14 = object : Migration(13, 14) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `vault_folders` (
                        `id` TEXT NOT NULL,
                        `ownerUid` TEXT NOT NULL,
                        `name` TEXT NOT NULL,
                        `parentId` TEXT,
                        `syncStatus` TEXT NOT NULL,
                        `createdAtMillis` INTEGER NOT NULL,
                        `updatedAtMillis` INTEGER NOT NULL,
                        PRIMARY KEY(`id`)
                    )
                    """.trimIndent()
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_vault_folders_ownerUid` ON `vault_folders` (`ownerUid`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_vault_folders_parentId` ON `vault_folders` (`parentId`)")
                db.execSQL("ALTER TABLE `documents` ADD COLUMN `folderId` TEXT DEFAULT NULL")
            }
        }

        private val MIGRATION_14_15 = object : Migration(14, 15) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE `diary` ADD COLUMN `feranu` TEXT NOT NULL DEFAULT ''")
            }
        }

        private val MIGRATION_15_16 = object : Migration(15, 16) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "ALTER TABLE `forest_tree_nodes` ADD COLUMN `cadreClass` TEXT NOT NULL DEFAULT ''"
                )
            }
        }

        private val MIGRATION_16_17 = object : Migration(16, 17) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `digital_diary` (
                        `id` TEXT NOT NULL,
                        `ownerUid` TEXT NOT NULL,
                        `date` TEXT NOT NULL,
                        `time` TEXT NOT NULL,
                        `title` TEXT NOT NULL,
                        `beatOrLocation` TEXT NOT NULL,
                        `content` TEXT NOT NULL,
                        `attachmentsJson` TEXT NOT NULL,
                        `isPinned` INTEGER NOT NULL,
                        `authorName` TEXT NOT NULL,
                        `syncStatus` TEXT NOT NULL,
                        `createdAtMillis` INTEGER NOT NULL,
                        `updatedAtMillis` INTEGER NOT NULL,
                        PRIMARY KEY(`id`)
                    )
                    """.trimIndent()
                )
            }
        }

        private val MIGRATION_17_18 = object : Migration(17, 18) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `map_folders` (
                        `id` TEXT NOT NULL,
                        `ownerUid` TEXT NOT NULL,
                        `name` TEXT NOT NULL,
                        `parentId` TEXT,
                        `colorHex` TEXT NOT NULL,
                        `isExpanded` INTEGER NOT NULL,
                        `isVisible` INTEGER NOT NULL,
                        `sortOrder` INTEGER NOT NULL,
                        `isDefaultSeed` INTEGER NOT NULL,
                        `syncStatus` TEXT NOT NULL,
                        `createdAtMillis` INTEGER NOT NULL,
                        `updatedAtMillis` INTEGER NOT NULL,
                        PRIMARY KEY(`id`)
                    )
                    """.trimIndent()
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_map_folders_ownerUid` ON `map_folders` (`ownerUid`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_map_folders_parentId` ON `map_folders` (`parentId`)")
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `map_layers` (
                        `id` TEXT NOT NULL,
                        `ownerUid` TEXT NOT NULL,
                        `folderId` TEXT NOT NULL,
                        `name` TEXT NOT NULL,
                        `fileName` TEXT NOT NULL,
                        `sourceType` TEXT NOT NULL,
                        `colorHex` TEXT NOT NULL,
                        `isVisible` INTEGER NOT NULL,
                        `placemarkCount` INTEGER NOT NULL,
                        `lineCount` INTEGER NOT NULL,
                        `polygonCount` INTEGER NOT NULL,
                        `featuresJson` TEXT NOT NULL,
                        `localRawPath` TEXT NOT NULL,
                        `syncStatus` TEXT NOT NULL,
                        `createdAtMillis` INTEGER NOT NULL,
                        `updatedAtMillis` INTEGER NOT NULL,
                        PRIMARY KEY(`id`)
                    )
                    """.trimIndent()
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_map_layers_ownerUid` ON `map_layers` (`ownerUid`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_map_layers_folderId` ON `map_layers` (`folderId`)")
            }
        }

        fun getInstance(context: Context): KhodiyarDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    KhodiyarDatabase::class.java,
                    "khodiyar_round_field.db"
                ).addMigrations(MIGRATION_1_2, MIGRATION_2_3, MIGRATION_3_4, MIGRATION_4_5, MIGRATION_5_6, MIGRATION_6_7, MIGRATION_7_8, MIGRATION_8_9, MIGRATION_9_10, MIGRATION_10_11, MIGRATION_11_12, MIGRATION_12_13, MIGRATION_13_14, MIGRATION_14_15, MIGRATION_15_16, MIGRATION_16_17, MIGRATION_17_18)
                    .fallbackToDestructiveMigration(true)
                    .build()
                    .also { INSTANCE = it }
            }
        }
    }
}
