package com.remoteplus.core.database

import androidx.room.testing.MigrationTestHelper
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class DatabaseMigrationTest {
    @get:Rule
    val helper: MigrationTestHelper = MigrationTestHelper(
        InstrumentationRegistry.getInstrumentation(),
        RemotePlusDatabase::class.java,
    )

    @Test
    fun migrate1To2PreservesExistingPairedDevicesAndCreatesV2Tables() {
        val dbName = "migration-test-1-to-2.db"
        helper.createDatabase(dbName, 1).use { db ->
            db.execSQL(
                """
                INSERT INTO paired_devices (pairing_id, profile_id, brand, model, name, room, created_at_epoch_ms)
                VALUES ('pair-1', 'tv-sanyo-ds32224', 'Sanyo', 'DS32224', 'Living TV', 'Living Room', 1700000000000)
                """.trimIndent(),
            )
        }

        val migrated = helper.runMigrationsAndValidate(dbName, 2, true, RemotePlusDatabase.MIGRATION_1_2)
        migrated.query("SELECT pairing_id, name, category, is_favorite, protocol_label FROM paired_devices").use { cursor ->
            assertEquals(true, cursor.moveToFirst())
            assertEquals("pair-1", cursor.getString(0))
            assertEquals("Living TV", cursor.getString(1))
            assertEquals("TV", cursor.getString(2))
            assertEquals(0, cursor.getInt(3))
            assertEquals("NEC", cursor.getString(4))
        }
        migrated.close()
    }

    @Test
    fun migrate2To3PreservesExistingDevicesAndSeedsDefaultHome() {
        val dbName = "migration-test-2-to-3.db"
        helper.createDatabase(dbName, 2).use { db ->
            db.execSQL(
                """
                INSERT INTO paired_devices (pairing_id, profile_id, brand, model, name, room, created_at_epoch_ms, category, is_favorite, protocol_label)
                VALUES ('pair-ac-1', 'ac-lg-standard-28', 'LG', 'Standard Split', 'Bedroom AC', 'Bedroom', 1700000000001, 'AC', 1, 'LG28')
                """.trimIndent(),
            )
        }

        val migrated = helper.runMigrationsAndValidate(dbName, 3, true, RemotePlusDatabase.MIGRATION_2_3)
        migrated.query("SELECT pairing_id, name, category, is_favorite FROM paired_devices").use { cursor ->
            assertEquals(true, cursor.moveToFirst())
            assertEquals("pair-ac-1", cursor.getString(0))
            assertEquals("Bedroom AC", cursor.getString(1))
            assertEquals("AC", cursor.getString(2))
            assertEquals(1, cursor.getInt(3))
        }
        migrated.query("SELECT id, name, timezone_id, is_default FROM homes WHERE id = 1").use { cursor ->
            assertEquals(true, cursor.moveToFirst())
            assertEquals("My Smart Home", cursor.getString(1))
            assertEquals("Asia/Jakarta", cursor.getString(2))
            assertEquals(1, cursor.getInt(3))
        }
        migrated.close()
    }

    @Test
    fun migrate1To3EndToEndPreservesRecords() {
        val dbName = "migration-test-1-to-3.db"
        helper.createDatabase(dbName, 1).use { db ->
            db.execSQL(
                """
                INSERT INTO paired_devices (pairing_id, profile_id, brand, model, name, room, created_at_epoch_ms)
                VALUES ('pair-legacy', 'tv-sanyo-ds32224', 'Sanyo', 'DS32224', 'Den TV', 'Den', 1700000000002)
                """.trimIndent(),
            )
        }

        val migrated = helper.runMigrationsAndValidate(
            dbName,
            3,
            true,
            RemotePlusDatabase.MIGRATION_1_2,
            RemotePlusDatabase.MIGRATION_2_3,
        )
        migrated.query("SELECT name FROM paired_devices WHERE pairing_id = 'pair-legacy'").use { cursor ->
            assertEquals(true, cursor.moveToFirst())
            assertEquals("Den TV", cursor.getString(0))
        }
        migrated.query("SELECT count(*) FROM iot_devices").use { cursor ->
            assertEquals(true, cursor.moveToFirst())
            assertEquals(0, cursor.getInt(0))
        }
        migrated.close()
    }

    @Test
    fun migrate3To4AddsExtendedAcColumnsAnd1To4PreservesData() {
        val dbName = "migration-test-1-to-4.db"
        helper.createDatabase(dbName, 2).use { db ->
            db.execSQL(
                """
                INSERT INTO paired_devices (pairing_id, profile_id, brand, model, name, room, created_at_epoch_ms, category, is_favorite, protocol_label)
                VALUES ('pair-ac-v2', 'ac-daikin-arc433', 'Daikin', 'ARC433', 'Living AC', 'Living Room', 1700000000003, 'AC', 1, 'Daikin')
                """.trimIndent(),
            )
            db.execSQL(
                """
                INSERT INTO desired_states (device_id, protocol, power_on, temperature_c, mode, fan_speed, swing, updated_at_epoch_ms)
                VALUES (1, 'DAIKIN_ARC', 1, 22, 'COOL', 'AUTO', 1, 1700000000004)
                """.trimIndent(),
            )
        }

        val migrated = helper.runMigrationsAndValidate(
            dbName,
            4,
            true,
            RemotePlusDatabase.MIGRATION_2_3,
            RemotePlusDatabase.MIGRATION_3_4,
        )
        migrated.query(
            "SELECT horizontal_swing, airflow_direction, timer_minutes, sleep_mode, turbo_mode, eco_mode, quiet_mode, display_led_on, last_commanded_summary FROM desired_states WHERE device_id = 1",
        ).use { cursor ->
            assertEquals(true, cursor.moveToFirst())
            assertEquals(0, cursor.getInt(0))
            assertEquals("AUTO", cursor.getString(1))
            assertEquals(0, cursor.getInt(2))
            assertEquals(0, cursor.getInt(3))
            assertEquals(0, cursor.getInt(4))
            assertEquals(0, cursor.getInt(5))
            assertEquals(0, cursor.getInt(6))
            assertEquals(1, cursor.getInt(7))
            assertEquals("", cursor.getString(8))
        }
        migrated.close()
    }

    @Test
    fun migrate4To5AddsTuyaAutomationAndFaultColumns() {
        val dbName = "migration-test-4-to-5.db"
        helper.createDatabase(dbName, 4).use { db ->
            db.execSQL(
                """
                INSERT INTO iot_device_states (device_id, online, physical_child_lock, active_countdown_sec, confirmation_source, last_seen_epoch_ms)
                VALUES (42, 1, 0, 0, 'READBACK_CONFIRMED', 1700000000010)
                """.trimIndent(),
            )
            db.execSQL(
                """
                INSERT INTO automation_rules (home_id, name, rule_type, enabled, hour, minute, days_of_week_mask, duration_minutes, below_watts_duration_minutes, timezone_id, missed_run_policy, execution_owner, cooldown_seconds, actions_json, last_run_epoch_ms, last_outcome)
                VALUES (1, 'Evening Lights', 'SCHEDULE', 1, 18, 0, 127, 0, 40, 'Asia/Jakarta', 'SKIP_STALE_ON', 'ANDROID_ALARM', 60, '[]', 0, 'Never run')
                """.trimIndent(),
            )
        }

        val migrated = helper.runMigrationsAndValidate(dbName, 5, true, RemotePlusDatabase.MIGRATION_4_5)
        migrated.query("SELECT fault_code FROM iot_device_states WHERE device_id = 42").use { c ->
            assertEquals(true, c.moveToFirst())
            assertEquals(0, c.getInt(0))
        }
        migrated.query(
            "SELECT end_hour, end_minute, solar_offset_minutes, circulate_on_minutes, circulate_off_minutes, inching_seconds, condition_logic, conditions_json FROM automation_rules WHERE name = 'Evening Lights'",
        ).use { c ->
            assertEquals(true, c.moveToFirst())
            assertEquals(23, c.getInt(0))
            assertEquals(0, c.getInt(1))
            assertEquals(0, c.getInt(2))
            assertEquals(15, c.getInt(3))
            assertEquals(15, c.getInt(4))
            assertEquals(60, c.getInt(5))
            assertEquals("ALL_AND", c.getString(6))
            assertEquals("[]", c.getString(7))
        }
        migrated.close()
    }

    @Test
    fun migrate1To5EndToEndPreservesRecords() {
        val dbName = "migration-test-1-to-5.db"
        helper.createDatabase(dbName, 1).use { db ->
            db.execSQL(
                """
                INSERT INTO paired_devices (pairing_id, profile_id, brand, model, name, room, created_at_epoch_ms)
                VALUES ('pair-v1-to-v5', 'tv-sanyo-ds32224', 'Sanyo', 'DS32224', 'Studio TV', 'Studio', 1700000000020)
                """.trimIndent(),
            )
        }

        val migrated = helper.runMigrationsAndValidate(
            dbName,
            5,
            true,
            RemotePlusDatabase.MIGRATION_1_2,
            RemotePlusDatabase.MIGRATION_2_3,
            RemotePlusDatabase.MIGRATION_3_4,
            RemotePlusDatabase.MIGRATION_4_5,
        )
        migrated.query("SELECT name FROM paired_devices WHERE pairing_id = 'pair-v1-to-v5'").use { c ->
            assertEquals(true, c.moveToFirst())
            assertEquals("Studio TV", c.getString(0))
        }
        migrated.close()
    }

    @Test
    fun migrate5To6CreatesAiSessionsAndMessagesTables() {
        val dbName = "migration-test-5-to-6.db"
        helper.createDatabase(dbName, 5).use { db ->
            db.execSQL(
                """
                INSERT INTO paired_devices (pairing_id, profile_id, brand, model, name, room, created_at_epoch_ms, category, is_favorite, protocol_label)
                VALUES ('pair-ac-v5', 'ac-lg-standard-28', 'LG', 'Split AC', 'LG Bedroom', 'Bedroom', 1700000000050, 'AC', 1, 'LG28')
                """.trimIndent(),
            )
        }

        val migrated = helper.runMigrationsAndValidate(dbName, 6, true, RemotePlusDatabase.MIGRATION_5_6)
        migrated.execSQL(
            "INSERT INTO ai_sessions (id, title, created_at_epoch_ms, updated_at_epoch_ms) VALUES (1, 'Default', 100, 200)",
        )
        migrated.execSQL(
            "INSERT INTO ai_messages (session_id, from_user, text, tool_results_json, origin_prompt, timestamp_epoch_ms) VALUES (1, 1, 'Turn on LG Bedroom', '[]', '', 150)",
        )
        migrated.query("SELECT text FROM ai_messages WHERE session_id = 1").use { c ->
            assertEquals(true, c.moveToFirst())
            assertEquals("Turn on LG Bedroom", c.getString(0))
        }
        migrated.close()
    }

    @Test
    fun migrate6To7PreservesIotDevicesAndAddsUnifiedSchemaColumns() {
        val dbName = "migration-test-6-to-7.db"
        helper.createDatabase(dbName, 6).use { db ->
            db.execSQL(
                """
                INSERT INTO iot_devices (
                    id, home_id, external_id, name, room, brand, model, category, transport_type,
                    protocol_version, dps_profile, ip_address, port, credential_ref, capabilities_json,
                    is_favorite, app_child_lock, physical_child_lock, bypass_allowed_in_scenes, cooldown_ms,
                    relay_restore_mode, led_mode, is_submeter, is_high_risk_load, created_at_epoch_ms
                ) VALUES (
                    77, 1, 'dev123', 'Kitchen Plug', 'Kitchen', 'Tuya', 'SP201', 'SMART_PLUG', 'TUYA_LAN',
                    '3.4', 'TUYA_PLUG_METERING_V1', '192.168.1.50', 6668, 'key-1', '[]',
                    1, 0, 0, 0, 1500,
                    'RESTORE_LAST', 'INDICATE_ON_OFF', 0, 0, 1700000000090
                )
                """.trimIndent(),
            )
            db.execSQL(
                """
                INSERT INTO iot_device_states (
                    device_id, online, power_on, physical_child_lock, active_countdown_sec, confirmation_source, last_seen_epoch_ms, fault_code
                ) VALUES (77, 1, 1, 0, 0, 'READBACK_CONFIRMED', 1700000000095, 0)
                """.trimIndent(),
            )
        }

        val migrated = helper.runMigrationsAndValidate(dbName, 7, true, RemotePlusDatabase.MIGRATION_6_7)
        migrated.query(
            """
            SELECT id, name, catalog_profile_key, schema_json, protocol_family,
                   gateway_required, requires_high_risk_confirm
            FROM iot_devices WHERE id = 77
            """.trimIndent(),
        ).use { c ->
            assertEquals(true, c.moveToFirst())
            assertEquals(77L, c.getLong(0))
            assertEquals("Kitchen Plug", c.getString(1))
            assertEquals("", c.getString(2))
            assertEquals("", c.getString(3))
            assertEquals("", c.getString(4))
            assertEquals(0, c.getInt(5))
            assertEquals(0, c.getInt(6))
        }
        migrated.query(
            "SELECT device_id, online, dynamic_dp_values_json FROM iot_device_states WHERE device_id = 77",
        ).use { c ->
            assertEquals(true, c.moveToFirst())
            assertEquals(77L, c.getLong(0))
            assertEquals(1, c.getInt(1))
            assertEquals("{}", c.getString(2))
        }
        migrated.close()
    }

    @Test
    fun migrate1To7EndToEndPreservesRecords() {
        val dbName = "migration-test-1-to-7.db"
        helper.createDatabase(dbName, 1).use { db ->
            db.execSQL(
                """
                INSERT INTO paired_devices (pairing_id, profile_id, brand, model, name, room, created_at_epoch_ms)
                VALUES ('pair-v1-to-v7', 'tv-samsung-bn59', 'Samsung', 'BN59', 'Living TV', 'Living Room', 1700000000099)
                """.trimIndent(),
            )
        }

        val migrated = helper.runMigrationsAndValidate(
            dbName,
            7,
            true,
            RemotePlusDatabase.MIGRATION_1_2,
            RemotePlusDatabase.MIGRATION_2_3,
            RemotePlusDatabase.MIGRATION_3_4,
            RemotePlusDatabase.MIGRATION_4_5,
            RemotePlusDatabase.MIGRATION_5_6,
            RemotePlusDatabase.MIGRATION_6_7,
        )
        migrated.query("SELECT name FROM paired_devices WHERE pairing_id = 'pair-v1-to-v7'").use { c ->
            assertEquals(true, c.moveToFirst())
            assertEquals("Living TV", c.getString(0))
        }
        migrated.close()
    }
}
