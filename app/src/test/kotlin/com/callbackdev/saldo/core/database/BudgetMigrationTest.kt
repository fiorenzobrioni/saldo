package com.callbackdev.saldo.core.database

import android.app.Application
import android.content.Context
import androidx.room.Room
import androidx.sqlite.db.SupportSQLiteDatabase
import androidx.sqlite.db.SupportSQLiteOpenHelper
import androidx.sqlite.db.framework.FrameworkSQLiteOpenHelperFactory
import androidx.test.core.app.ApplicationProvider
import com.callbackdev.saldo.core.database.mapper.toDomain
import com.callbackdev.saldo.core.database.migration.ALL_MIGRATIONS
import com.callbackdev.saldo.core.domain.model.BudgetPeriodRule
import com.callbackdev.saldo.core.domain.model.BudgetPeriodType
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File
import java.time.LocalDate

/**
 * Version 5 to 6 on real rows (ADR 59): the one migration so far that rewrites
 * a table, so the schema alone does not say the data survived. The database is
 * built from the exported `5.json` and opened by Room, which runs the migration
 * and validates the result against the entities, all on the JVM: the CI sees it.
 */
@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class)
class BudgetMigrationTest {

    private val context: Context = ApplicationProvider.getApplicationContext()

    @Test
    fun `budgets keep their cap and their watermarks, as calendar months`() = runBlocking {
        createVersion5 { db ->
            db.execSQL(
                "INSERT INTO categories (id, name, type, color, icon, sortOrder, sortOrderIncome, isDefault) " +
                    "VALUES (10, 'Groceries', 'EXPENSE', 1, 'cart', 0, 0, 0)",
            )
            // Proleptic months: 24318 is July 2026, 24311 is December 2025.
            db.execSQL("INSERT INTO budgets VALUES (4, NULL, 200000, 'EUR', 24318, 24311)")
            db.execSQL("INSERT INTO budgets VALUES (7, 10, 50000, 'EUR', NULL, NULL)")
        }

        val database = Room.databaseBuilder(context, SaldoDatabase::class.java, DATABASE)
            .addMigrations(*ALL_MIGRATIONS)
            .allowMainThreadQueries()
            .build()
        val (overall, groceries) = database.budgetDao().getAll().map { it.toDomain() }

        assertEquals(4L, overall.id)
        assertEquals("2000.00", overall.amount.toPlainString())
        assertEquals(BudgetPeriodRule(BudgetPeriodType.MONTH, 1), overall.periodRule)
        assertNull(overall.carryOver)
        assertEquals(LocalDate.of(2026, 7, 1), overall.lastNotified80Period)
        assertEquals(LocalDate.of(2025, 12, 1), overall.lastNotified100Period)
        assertEquals(10L, groceries.categoryId)
        assertNull(groceries.lastNotified80Period)
        assertNull(groceries.lastNotified100Period)

        // The foreign key and the ids came along too.
        database.categoryDao().deleteById(10L)
        assertEquals(listOf(4L), database.budgetDao().getAll().map { it.id })
        assertEquals(8L, database.budgetDao().insert(database.budgetDao().getAll().single().copy(id = 0L)))
        database.close()
    }

    private fun createVersion5(fill: (SupportSQLiteDatabase) -> Unit) {
        val schema = Json.parseToJsonElement(File(SCHEMA).readText()).jsonObject.getValue("database").jsonObject
        val statements = schema.getValue("entities").jsonArray.map { it.jsonObject }.flatMap { entity ->
            val table = entity.getValue("tableName").jsonPrimitive.content
            val indices = entity["indices"]?.jsonArray.orEmpty().map { it.jsonObject }
            (listOf(entity) + indices).map {
                it.getValue("createSql").jsonPrimitive.content.replace("\${TABLE_NAME}", table)
            }
        } + schema.getValue("setupQueries").jsonArray.map { it.jsonPrimitive.content }
        val callback = object : SupportSQLiteOpenHelper.Callback(VERSION) {
            override fun onCreate(db: SupportSQLiteDatabase) {
                statements.forEach(db::execSQL)
                fill(db)
            }

            override fun onUpgrade(db: SupportSQLiteDatabase, oldVersion: Int, newVersion: Int) = Unit
        }
        FrameworkSQLiteOpenHelperFactory().create(
            SupportSQLiteOpenHelper.Configuration.builder(context).name(DATABASE).callback(callback).build(),
        ).use { it.writableDatabase }
    }

    private companion object {
        const val DATABASE = "budget-migration-test.db"
        const val VERSION = 5
        const val SCHEMA = "schemas/com.callbackdev.saldo.core.database.SaldoDatabase/5.json"
    }
}
