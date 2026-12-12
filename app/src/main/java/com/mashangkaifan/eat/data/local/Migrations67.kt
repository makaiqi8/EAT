package com.mashangkaifan.eat.data.local

import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

val MIGRATION_6_7 = object : Migration(6, 7) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("""
            CREATE TABLE `new_cart_items` (
                `ownerId` TEXT NOT NULL, `kitchenId` TEXT NOT NULL, `recipeId` TEXT NOT NULL,
                `quantity` INTEGER NOT NULL, `gatheringId` TEXT NOT NULL DEFAULT '',
                PRIMARY KEY(`ownerId`, `kitchenId`, `gatheringId`, `recipeId`),
                FOREIGN KEY(`recipeId`) REFERENCES `recipes`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE
            )
        """.trimIndent())
        db.execSQL("INSERT INTO `new_cart_items` SELECT `ownerId`,`kitchenId`,`recipeId`,`quantity`,'' FROM `cart_items`")
        db.execSQL("DROP TABLE `cart_items`")
        db.execSQL("ALTER TABLE `new_cart_items` RENAME TO `cart_items`")
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_cart_items_recipeId` ON `cart_items` (`recipeId`)")
        db.execSQL("ALTER TABLE `orders` ADD COLUMN `gatheringId` TEXT NOT NULL DEFAULT ''")
        db.execSQL("ALTER TABLE `orders` ADD COLUMN `submitterId` TEXT NOT NULL DEFAULT ''")
        db.execSQL("ALTER TABLE `orders` ADD COLUMN `ownerDisplayName` TEXT NOT NULL DEFAULT ''")
        db.execSQL("UPDATE `orders` SET `submitterId` = `ownerId`")
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_orders_ownerId_kitchenId_gatheringId` ON `orders` (`ownerId`,`kitchenId`,`gatheringId`)")
        db.execSQL("ALTER TABLE `sync_operations` ADD COLUMN `gatheringId` TEXT NOT NULL DEFAULT ''")
        db.execSQL("DROP INDEX IF EXISTS `index_sync_operations_ownerId_kitchenId_status_createdAt`")
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_sync_operations_ownerId_kitchenId_gatheringId_status_createdAt` ON `sync_operations` (`ownerId`,`kitchenId`,`gatheringId`,`status`,`createdAt`)")
        db.execSQL("""CREATE TABLE `contacts` (`cacheOwnerId` TEXT NOT NULL, `id` TEXT NOT NULL, `userId` TEXT NOT NULL,
            `publicCode` TEXT NOT NULL, `nickname` TEXT NOT NULL, `status` TEXT NOT NULL,
            `direction` TEXT NOT NULL, PRIMARY KEY(`cacheOwnerId`,`id`))""".trimIndent())
        db.execSQL("""CREATE TABLE `gatherings` (`cacheOwnerId` TEXT NOT NULL, `id` TEXT NOT NULL, `hostId` TEXT NOT NULL,
            `kitchenId` TEXT NOT NULL, `title` TEXT NOT NULL, `visibility` TEXT NOT NULL,
            `status` TEXT NOT NULL, `inviteCode` TEXT NOT NULL, `startsAt` TEXT NOT NULL,
            `endsAt` TEXT NOT NULL, PRIMARY KEY(`cacheOwnerId`,`id`))""".trimIndent())
        db.execSQL("""CREATE TABLE `gathering_members` (`cacheOwnerId` TEXT NOT NULL, `gatheringId` TEXT NOT NULL,
            `userId` TEXT NOT NULL, `publicCode` TEXT NOT NULL, `nickname` TEXT NOT NULL,
            `role` TEXT NOT NULL, `status` TEXT NOT NULL, PRIMARY KEY(`cacheOwnerId`,`gatheringId`,`userId`))""".trimIndent())
        db.execSQL("""CREATE TABLE `gathering_recipes` (`cacheOwnerId` TEXT NOT NULL, `gatheringId` TEXT NOT NULL,
            `recipeId` TEXT NOT NULL, `payloadJson` TEXT NOT NULL,
            PRIMARY KEY(`cacheOwnerId`,`gatheringId`,`recipeId`))""".trimIndent())
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_gathering_recipes_cacheOwnerId_gatheringId` ON `gathering_recipes` (`cacheOwnerId`,`gatheringId`)")
    }
}
