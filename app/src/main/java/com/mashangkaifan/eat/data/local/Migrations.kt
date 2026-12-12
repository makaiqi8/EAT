package com.mashangkaifan.eat.data.local

import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

val MIGRATION_1_2 = object : Migration(1, 2) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS `kitchens` (
                `id` TEXT NOT NULL,
                `ownerId` TEXT NOT NULL,
                `name` TEXT NOT NULL,
                `visibility` TEXT NOT NULL,
                PRIMARY KEY(`id`)
            )
            """.trimIndent(),
        )
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_kitchens_ownerId` ON `kitchens` (`ownerId`)")
    }
}

val MIGRATION_2_3 = object : Migration(2, 3) {
    override fun migrate(db: SupportSQLiteDatabase) {
        val statements = mutableListOf<String>()

        statements += """
            CREATE TABLE IF NOT EXISTS `new_recipes` (
                `id` TEXT NOT NULL,
                `ownerId` TEXT NOT NULL,
                `kitchenId` TEXT NOT NULL,
                `title` TEXT NOT NULL,
                `description` TEXT NOT NULL,
                `category` TEXT NOT NULL,
                `imageRes` INTEGER NOT NULL,
                `minutes` INTEGER NOT NULL,
                `rating` REAL NOT NULL,
                `difficulty` TEXT NOT NULL,
                `tagsJson` TEXT NOT NULL,
                `status` TEXT NOT NULL,
                `version` INTEGER NOT NULL,
                `updatedAt` INTEGER NOT NULL,
                `deletedAt` INTEGER,
                PRIMARY KEY(`id`)
            )
        """.trimIndent()
        statements += """
            INSERT INTO `new_recipes`
            SELECT `id`, 'legacy-demo', `kitchenId`, `title`, `description`, `category`, `imageRes`,
                   `minutes`, `rating`, `difficulty`, `tagsJson`, `status`, `version`, `updatedAt`, `deletedAt`
            FROM `recipes`
        """.trimIndent()
        statements += """
            CREATE TABLE IF NOT EXISTS `new_orders` (
                `id` TEXT NOT NULL,
                `ownerId` TEXT NOT NULL,
                `kitchenId` TEXT NOT NULL,
                `clientOpId` TEXT NOT NULL,
                `status` TEXT NOT NULL,
                `createdAt` TEXT NOT NULL,
                `version` INTEGER NOT NULL,
                PRIMARY KEY(`id`)
            )
        """.trimIndent()
        statements += """
            INSERT INTO `new_orders`
            SELECT `id`, 'legacy-demo', `kitchenId`, `clientOpId`, `status`, `createdAt`, `version`
            FROM `orders`
        """.trimIndent()

        for (table in listOf("ingredients", "steps", "cart_items", "order_items", "meal_plans")) {
            statements += "CREATE TABLE IF NOT EXISTS `backup_$table` AS SELECT * FROM `$table`"
        }
        for (table in listOf("cart_items", "meal_plans", "ingredients", "steps", "order_items", "orders", "recipes")) {
            statements += "DROP TABLE IF EXISTS `$table`"
        }
        statements += "ALTER TABLE `new_recipes` RENAME TO `recipes`"
        statements += "ALTER TABLE `new_orders` RENAME TO `orders`"

        statements += """
            CREATE TABLE IF NOT EXISTS `ingredients` (
                `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                `recipeId` TEXT NOT NULL,
                `body` TEXT NOT NULL,
                `position` INTEGER NOT NULL,
                FOREIGN KEY(`recipeId`) REFERENCES `recipes`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE
            )
        """.trimIndent()
        statements += "INSERT INTO `ingredients` SELECT `id`, `recipeId`, `body`, `position` FROM `backup_ingredients`"
        statements += """
            CREATE TABLE IF NOT EXISTS `steps` (
                `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                `recipeId` TEXT NOT NULL,
                `body` TEXT NOT NULL,
                `position` INTEGER NOT NULL,
                FOREIGN KEY(`recipeId`) REFERENCES `recipes`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE
            )
        """.trimIndent()
        statements += "INSERT INTO `steps` SELECT `id`, `recipeId`, `body`, `position` FROM `backup_steps`"
        statements += """
            CREATE TABLE IF NOT EXISTS `cart_items` (
                `ownerId` TEXT NOT NULL,
                `kitchenId` TEXT NOT NULL,
                `recipeId` TEXT NOT NULL,
                `quantity` INTEGER NOT NULL,
                PRIMARY KEY(`ownerId`, `kitchenId`, `recipeId`),
                FOREIGN KEY(`recipeId`) REFERENCES `recipes`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE
            )
        """.trimIndent()
        statements += "INSERT INTO `cart_items` SELECT 'legacy-demo', `kitchenId`, `recipeId`, `quantity` FROM `backup_cart_items`"
        statements += """
            CREATE TABLE IF NOT EXISTS `order_items` (
                `orderId` TEXT NOT NULL,
                `recipeId` TEXT NOT NULL,
                `titleSnapshot` TEXT NOT NULL,
                `quantity` INTEGER NOT NULL,
                PRIMARY KEY(`orderId`, `recipeId`),
                FOREIGN KEY(`orderId`) REFERENCES `orders`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE
            )
        """.trimIndent()
        statements += "INSERT INTO `order_items` SELECT `orderId`, `recipeId`, `titleSnapshot`, `quantity` FROM `backup_order_items`"
        statements += """
            CREATE TABLE IF NOT EXISTS `meal_plans` (
                `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                `ownerId` TEXT NOT NULL,
                `kitchenId` TEXT NOT NULL,
                `date` TEXT NOT NULL,
                `slot` TEXT NOT NULL,
                `recipeId` TEXT NOT NULL,
                `version` INTEGER NOT NULL,
                `updatedAt` INTEGER NOT NULL,
                FOREIGN KEY(`recipeId`) REFERENCES `recipes`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE
            )
        """.trimIndent()
        statements += """
            INSERT INTO `meal_plans`
            SELECT `id`, 'legacy-demo', `kitchenId`, `date`, `slot`, `recipeId`, `version`, `updatedAt`
            FROM `backup_meal_plans`
        """.trimIndent()

        statements += "CREATE TABLE IF NOT EXISTS `new_fridge_items` AS SELECT * FROM `fridge_items`"
        statements += "DROP TABLE IF EXISTS `fridge_items`"
        statements += """
            CREATE TABLE IF NOT EXISTS `fridge_items` (
                `id` TEXT NOT NULL,
                `ownerId` TEXT NOT NULL,
                `kitchenId` TEXT NOT NULL,
                `name` TEXT NOT NULL,
                `amount` TEXT NOT NULL,
                `daysLeft` INTEGER NOT NULL,
                `consumed` INTEGER NOT NULL,
                `version` INTEGER NOT NULL,
                `updatedAt` INTEGER NOT NULL,
                PRIMARY KEY(`id`)
            )
        """.trimIndent()
        statements += """
            INSERT INTO `fridge_items`
            SELECT `id`, 'legacy-demo', `kitchenId`, `name`, `amount`, `daysLeft`, `consumed`, `version`, `updatedAt`
            FROM `new_fridge_items`
        """.trimIndent()
        statements += "DROP TABLE IF EXISTS `new_fridge_items`"

        statements += "CREATE TABLE IF NOT EXISTS `new_messages` AS SELECT * FROM `messages`"
        statements += "DROP TABLE IF EXISTS `messages`"
        statements += """
            CREATE TABLE IF NOT EXISTS `messages` (
                `id` TEXT NOT NULL,
                `ownerId` TEXT NOT NULL,
                `kitchenId` TEXT NOT NULL,
                `title` TEXT NOT NULL,
                `body` TEXT NOT NULL,
                `time` TEXT NOT NULL,
                `unread` INTEGER NOT NULL,
                `kind` TEXT NOT NULL,
                PRIMARY KEY(`id`)
            )
        """.trimIndent()
        statements += """
            INSERT INTO `messages`
            SELECT `id`, 'legacy-demo', `kitchenId`, `title`, `body`, `time`, `unread`, `kind`
            FROM `new_messages`
        """.trimIndent()
        statements += "DROP TABLE IF EXISTS `new_messages`"

        statements += "CREATE TABLE IF NOT EXISTS `new_posts` AS SELECT * FROM `posts`"
        statements += "DROP TABLE IF EXISTS `posts`"
        statements += """
            CREATE TABLE IF NOT EXISTS `posts` (
                `id` TEXT NOT NULL,
                `ownerId` TEXT NOT NULL,
                `kitchenId` TEXT NOT NULL,
                `title` TEXT NOT NULL,
                `author` TEXT NOT NULL,
                `imageRes` INTEGER NOT NULL,
                `likes` INTEGER NOT NULL,
                `tag` TEXT NOT NULL,
                PRIMARY KEY(`id`)
            )
        """.trimIndent()
        statements += """
            INSERT INTO `posts`
            SELECT `id`, 'legacy-demo', `kitchenId`, `title`, `author`, `imageRes`, `likes`, `tag`
            FROM `new_posts`
        """.trimIndent()
        statements += "DROP TABLE IF EXISTS `new_posts`"

        statements += listOf(
            "CREATE INDEX IF NOT EXISTS `index_recipes_ownerId_kitchenId` ON `recipes` (`ownerId`, `kitchenId`)",
            "CREATE INDEX IF NOT EXISTS `index_recipes_ownerId_kitchenId_category` ON `recipes` (`ownerId`, `kitchenId`, `category`)",
            "CREATE INDEX IF NOT EXISTS `index_ingredients_recipeId` ON `ingredients` (`recipeId`)",
            "CREATE UNIQUE INDEX IF NOT EXISTS `index_ingredients_recipeId_position` ON `ingredients` (`recipeId`, `position`)",
            "CREATE INDEX IF NOT EXISTS `index_steps_recipeId` ON `steps` (`recipeId`)",
            "CREATE UNIQUE INDEX IF NOT EXISTS `index_steps_recipeId_position` ON `steps` (`recipeId`, `position`)",
            "CREATE INDEX IF NOT EXISTS `index_cart_items_recipeId` ON `cart_items` (`recipeId`)",
            "CREATE INDEX IF NOT EXISTS `index_orders_ownerId_kitchenId` ON `orders` (`ownerId`, `kitchenId`)",
            "CREATE UNIQUE INDEX IF NOT EXISTS `index_orders_clientOpId` ON `orders` (`clientOpId`)",
            "CREATE INDEX IF NOT EXISTS `index_order_items_orderId` ON `order_items` (`orderId`)",
            "CREATE UNIQUE INDEX IF NOT EXISTS `index_meal_plans_ownerId_kitchenId_date_slot` ON `meal_plans` (`ownerId`, `kitchenId`, `date`, `slot`)",
            "CREATE INDEX IF NOT EXISTS `index_meal_plans_recipeId` ON `meal_plans` (`recipeId`)",
            "CREATE INDEX IF NOT EXISTS `index_fridge_items_ownerId_kitchenId` ON `fridge_items` (`ownerId`, `kitchenId`)",
            "CREATE INDEX IF NOT EXISTS `index_fridge_items_ownerId_kitchenId_daysLeft` ON `fridge_items` (`ownerId`, `kitchenId`, `daysLeft`)",
            "CREATE INDEX IF NOT EXISTS `index_messages_ownerId_kitchenId` ON `messages` (`ownerId`, `kitchenId`)",
            "CREATE INDEX IF NOT EXISTS `index_posts_ownerId_kitchenId` ON `posts` (`ownerId`, `kitchenId`)",
        )
        for (table in listOf("ingredients", "steps", "cart_items", "order_items", "meal_plans")) {
            statements += "DROP TABLE IF EXISTS `backup_$table`"
        }

        statements.forEach(db::execSQL)
    }
}

val MIGRATION_3_4 = object : Migration(3, 4) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("DROP TABLE IF EXISTS `new_orders`")
        db.execSQL("DROP TABLE IF EXISTS `new_order_items`")
        db.execSQL(
            """
            CREATE TABLE `new_orders` (
                `id` TEXT NOT NULL,
                `orderId` TEXT NOT NULL,
                `batchNumber` INTEGER NOT NULL,
                `pickupCode` TEXT NOT NULL,
                `ownerId` TEXT NOT NULL,
                `kitchenId` TEXT NOT NULL,
                `clientOpId` TEXT NOT NULL,
                `status` TEXT NOT NULL,
                `createdAt` TEXT NOT NULL,
                `version` INTEGER NOT NULL,
                PRIMARY KEY(`id`)
            )
            """.trimIndent(),
        )
        db.execSQL(
            """
            INSERT INTO `new_orders`
            SELECT `id`, `id`, 1, `id`, `ownerId`, `kitchenId`, `clientOpId`, `status`, `createdAt`, `version`
            FROM `orders`
            """.trimIndent(),
        )
        db.execSQL(
            """
            CREATE TABLE `new_order_items` (
                `orderId` TEXT NOT NULL,
                `recipeId` TEXT NOT NULL,
                `titleSnapshot` TEXT NOT NULL,
                `specSnapshot` TEXT NOT NULL,
                `quantity` INTEGER NOT NULL,
                `status` TEXT NOT NULL,
                `serverId` TEXT NOT NULL,
                PRIMARY KEY(`orderId`, `recipeId`),
                FOREIGN KEY(`orderId`) REFERENCES `orders`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE
            )
            """.trimIndent(),
        )
        db.execSQL(
            """
            INSERT INTO `new_order_items`
            SELECT `orderId`, `recipeId`, `titleSnapshot`, '', `quantity`, 'ACTIVE', ''
            FROM `order_items`
            """.trimIndent(),
        )
        db.execSQL("DROP TABLE `order_items`")
        db.execSQL("DROP TABLE `orders`")
        db.execSQL("ALTER TABLE `new_orders` RENAME TO `orders`")
        db.execSQL("ALTER TABLE `new_order_items` RENAME TO `order_items`")
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_orders_ownerId_kitchenId` ON `orders` (`ownerId`, `kitchenId`)")
        db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS `index_orders_clientOpId` ON `orders` (`clientOpId`)")
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_orders_orderId` ON `orders` (`orderId`)")
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_order_items_orderId` ON `order_items` (`orderId`)")
    }
}

val MIGRATION_4_5 = object : Migration(4, 5) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS `sync_operations` (
                `clientOpId` TEXT NOT NULL,
                `ownerId` TEXT NOT NULL,
                `kitchenId` TEXT NOT NULL,
                `payloadJson` TEXT NOT NULL,
                `status` TEXT NOT NULL,
                `attempts` INTEGER NOT NULL,
                `createdAt` INTEGER NOT NULL,
                `updatedAt` INTEGER NOT NULL,
                PRIMARY KEY(`clientOpId`)
            )
            """.trimIndent(),
        )
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_sync_operations_ownerId_kitchenId_status_createdAt` ON `sync_operations` (`ownerId`, `kitchenId`, `status`, `createdAt`)")
    }
}

val MIGRATION_5_6 = object : Migration(5, 6) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("ALTER TABLE `recipes` ADD COLUMN `coverUrl` TEXT NOT NULL DEFAULT ''")
        db.execSQL("ALTER TABLE `recipes` ADD COLUMN `visibility` TEXT NOT NULL DEFAULT 'PRIVATE'")
        db.execSQL("ALTER TABLE `recipes` ADD COLUMN `servings` INTEGER NOT NULL DEFAULT 1")
        db.execSQL("ALTER TABLE `recipes` ADD COLUMN `specsJson` TEXT NOT NULL DEFAULT '[]'")
        db.execSQL("ALTER TABLE `recipes` ADD COLUMN `nutritionJson` TEXT NOT NULL DEFAULT '{}'")
        db.execSQL("ALTER TABLE `recipes` ADD COLUMN `mustOrder` INTEGER NOT NULL DEFAULT 0")
        db.execSQL("ALTER TABLE `recipes` ADD COLUMN `position` INTEGER NOT NULL DEFAULT 0")
        db.execSQL("ALTER TABLE `recipes` ADD COLUMN `sales` INTEGER NOT NULL DEFAULT 0")
        db.execSQL("ALTER TABLE `ingredients` ADD COLUMN `amount` TEXT NOT NULL DEFAULT ''")
        db.execSQL("ALTER TABLE `orders` ADD COLUMN `deletedAt` TEXT")
    }
}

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

        db.execSQL("""
            CREATE TABLE `contacts` (`cacheOwnerId` TEXT NOT NULL, `id` TEXT NOT NULL, `userId` TEXT NOT NULL,
                `publicCode` TEXT NOT NULL, `nickname` TEXT NOT NULL, `status` TEXT NOT NULL,
                `direction` TEXT NOT NULL, PRIMARY KEY(`cacheOwnerId`,`id`))
        """.trimIndent())
        db.execSQL("""
            CREATE TABLE `gatherings` (`cacheOwnerId` TEXT NOT NULL, `id` TEXT NOT NULL, `hostId` TEXT NOT NULL,
                `kitchenId` TEXT NOT NULL, `title` TEXT NOT NULL, `visibility` TEXT NOT NULL,
                `status` TEXT NOT NULL, `inviteCode` TEXT NOT NULL, `startsAt` TEXT NOT NULL,
                `endsAt` TEXT NOT NULL, PRIMARY KEY(`cacheOwnerId`,`id`))
        """.trimIndent())
        db.execSQL("""
            CREATE TABLE `gathering_members` (`cacheOwnerId` TEXT NOT NULL, `gatheringId` TEXT NOT NULL,
                `userId` TEXT NOT NULL, `publicCode` TEXT NOT NULL, `nickname` TEXT NOT NULL,
                `role` TEXT NOT NULL, `status` TEXT NOT NULL, PRIMARY KEY(`cacheOwnerId`,`gatheringId`,`userId`))
        """.trimIndent())
        db.execSQL("""
            CREATE TABLE `gathering_recipes` (`cacheOwnerId` TEXT NOT NULL, `gatheringId` TEXT NOT NULL,
                `recipeId` TEXT NOT NULL, `payloadJson` TEXT NOT NULL,
                PRIMARY KEY(`cacheOwnerId`,`gatheringId`,`recipeId`))
        """.trimIndent())
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_gathering_recipes_cacheOwnerId_gatheringId` ON `gathering_recipes` (`cacheOwnerId`,`gatheringId`)")
    }
}
