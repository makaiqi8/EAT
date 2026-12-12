package com.mashangkaifan.eat.data.local

import androidx.room.testing.MigrationTestHelper
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class MigrationTest {
    @get:Rule
    val helper = MigrationTestHelper(
        InstrumentationRegistry.getInstrumentation(),
        EatDatabase::class.java,
    )

    @Test
    fun migration2To3PreservesLegacyRowsAndDropsPriceColumns() {
        val databaseName = "migration-2-3.db"
        helper.createDatabase(databaseName, 2).use { database ->
            database.execSQL(
                """INSERT INTO recipes (id, kitchenId, title, description, category, imageRes, minutes, rating, difficulty, price, tagsJson, status, version, updatedAt, deletedAt)
                   VALUES ('legacy-r1', 'kitchen-family', '旧菜', '', '热菜', 1, 10, 5.0, '简单', 18, '[]', '正常', 1, 1, NULL)""",
            )
            database.execSQL(
                """INSERT INTO orders (id, kitchenId, clientOpId, status, total, createdAt, version)
                   VALUES ('ORD-LEGACY', 'kitchen-family', 'legacy-op', '已完成', 18, '昨天', 1)""",
            )
            database.execSQL(
                """INSERT INTO order_items (orderId, recipeId, titleSnapshot, priceSnapshot, quantity)
                   VALUES ('ORD-LEGACY', 'legacy-r1', '旧菜', 18, 2)""",
            )
        }

        helper.runMigrationsAndValidate(databaseName, 3, true, MIGRATION_2_3).use { database ->
            database.query("SELECT ownerId, kitchenId, title FROM recipes WHERE id = 'legacy-r1'").use { cursor ->
                assertTrue(cursor.moveToFirst())
                assertEquals("legacy-demo", cursor.getString(0))
                assertEquals("kitchen-family", cursor.getString(1))
                assertEquals("旧菜", cursor.getString(2))
            }
            database.query("SELECT titleSnapshot, quantity FROM order_items WHERE orderId = 'ORD-LEGACY'").use { cursor ->
                assertTrue(cursor.moveToFirst())
                assertEquals("旧菜", cursor.getString(0))
                assertEquals(2, cursor.getInt(1))
            }
            assertFalse(columnNames(database, "recipes").contains("price"))
            assertFalse(columnNames(database, "orders").contains("total"))
            assertFalse(columnNames(database, "order_items").contains("priceSnapshot"))
        }
    }

    @Test
    fun migration3To4AddsBatchFieldsAndPreservesOrders() {
        val databaseName = "migration-3-4.db"
        helper.createDatabase(databaseName, 3).use { database ->
            database.execSQL(
                """INSERT INTO orders (id, ownerId, kitchenId, clientOpId, status, createdAt, version)
                   VALUES ('ORD-LEGACY', 'legacy-demo', 'kitchen-family', 'legacy-op', '待接单', '昨天', 1)""",
            )
            database.execSQL(
                """INSERT INTO order_items (orderId, recipeId, titleSnapshot, quantity)
                   VALUES ('ORD-LEGACY', 'legacy-r1', '旧菜', 2)""",
            )
        }

        helper.runMigrationsAndValidate(databaseName, 4, true, MIGRATION_3_4).use { database ->
            database.query("SELECT orderId, batchNumber, pickupCode FROM orders WHERE id = 'ORD-LEGACY'").use { cursor ->
                assertTrue(cursor.moveToFirst())
                assertEquals("ORD-LEGACY", cursor.getString(0))
                assertEquals(1, cursor.getInt(1))
                assertEquals("ORD-LEGACY", cursor.getString(2))
            }
            database.query("SELECT specSnapshot, status, serverId FROM order_items WHERE orderId = 'ORD-LEGACY'").use { cursor ->
                assertTrue(cursor.moveToFirst())
                assertEquals("", cursor.getString(0))
                assertEquals("ACTIVE", cursor.getString(1))
                assertEquals("", cursor.getString(2))
            }
        }
    }

    @Test
    fun migration4To5CreatesSyncOperations() {
        val databaseName = "migration-4-5.db"
        helper.createDatabase(databaseName, 4).close()
        helper.runMigrationsAndValidate(databaseName, 5, true, MIGRATION_4_5).use { database ->
            val columns = columnNames(database, "sync_operations")
            assertTrue(columns.containsAll(listOf("clientOpId", "ownerId", "kitchenId", "payloadJson", "status", "attempts", "createdAt", "updatedAt")))
        }
    }


    @Test
    fun migration5To6AddsFullRecipeAndOrderFields() {
        val databaseName = "migration-5-6.db"
        helper.createDatabase(databaseName, 5).close()
        helper.runMigrationsAndValidate(databaseName, 6, true, MIGRATION_5_6).use { database ->
            val recipeColumns = columnNames(database, "recipes")
            assertTrue(recipeColumns.containsAll(listOf("coverUrl", "visibility", "specsJson", "nutritionJson", "servings", "position", "mustOrder", "sales")))
            assertTrue(columnNames(database, "ingredients").contains("amount"))
            assertTrue(columnNames(database, "orders").contains("deletedAt"))
            assertFalse(recipeColumns.contains("price"))
        }
    }


    @Test
    fun migration6To7PreservesKitchenRowsAndAddsEmptyGatheringScope() {
        val name = "migration-6-7.db"
        helper.createDatabase(name, 6).use { db ->
            db.execSQL("INSERT INTO recipes (id,ownerId,kitchenId,title,description,category,imageRes,minutes,rating,difficulty,tagsJson,status,version,updatedAt,coverUrl,visibility,servings,specsJson,nutritionJson,mustOrder,position,sales) VALUES ('r1','u1','k1','菜','','热菜',1,10,5.0,'简单','[]','PUBLISHED',1,1,'','PRIVATE',1,'[]','{}',0,1,0)")
            db.execSQL("INSERT INTO cart_items (ownerId,kitchenId,recipeId,quantity) VALUES ('u1','k1','r1',2)")
            db.execSQL("INSERT INTO orders (id,orderId,batchNumber,pickupCode,ownerId,kitchenId,clientOpId,status,createdAt,version) VALUES ('b1','o1',1,'1000','u1','k1','op-0000001','PENDING','昨天',1)")
            db.execSQL("INSERT INTO sync_operations (clientOpId,ownerId,kitchenId,payloadJson,status,attempts,createdAt,updatedAt) VALUES ('op-0000001','u1','k1','{}','PENDING',0,1,1)")
        }
        helper.runMigrationsAndValidate(name, 7, true, MIGRATION_6_7).use { db ->
            db.query("SELECT gatheringId,quantity FROM cart_items WHERE ownerId='u1'").use { cursor ->
                assertTrue(cursor.moveToFirst()); assertEquals("", cursor.getString(0)); assertEquals(2, cursor.getInt(1))
            }
            db.query("SELECT gatheringId,submitterId FROM orders WHERE id='b1'").use { cursor ->
                assertTrue(cursor.moveToFirst()); assertEquals("", cursor.getString(0)); assertEquals("u1", cursor.getString(1))
            }
            db.query("SELECT gatheringId FROM sync_operations WHERE clientOpId='op-0000001'").use { cursor ->
                assertTrue(cursor.moveToFirst()); assertEquals("", cursor.getString(0))
            }
            assertTrue(columnNames(db, "contacts").contains("cacheOwnerId"))
            assertTrue(columnNames(db, "gathering_recipes").contains("payloadJson"))
        }
    }

    private fun columnNames(database: androidx.sqlite.db.SupportSQLiteDatabase, table: String): Set<String> =
        database.query("PRAGMA table_info($table)").use { cursor ->
            buildSet {
                while (cursor.moveToNext()) add(cursor.getString(cursor.getColumnIndexOrThrow("name")))
            }
        }
}
