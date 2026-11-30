package com.remoteplus.core.database

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

@Database(
    entities = [
        PairedDeviceEntity::class,
        CustomProfileEntity::class,
        DesiredStateEntity::class,
        CommandReceiptEntity::class,
        ModelMetadataEntity::class,
        HomeEntity::class,
        HomeRoomEntity::class,
        DeviceGroupEntity::class,
        IotDeviceEntity::class,
        IotDeviceStateEntity::class,
        EnergySampleEntity::class,
        EnergyAggregateEntity::class,
        AutomationRuleEntity::class,
        SceneEntity::class,
        ExecutionLogEntity::class,
        AiSessionEntity::class,
        AiMessageEntity::class,
    ],
    version = 7,
    exportSchema = true,
)
abstract class RemotePlusDatabase : RoomDatabase() {
    abstract fun pairedDeviceDao(): PairedDeviceDao
    abstract fun customProfileDao(): CustomProfileDao
    abstract fun desiredStateDao(): DesiredStateDao
    abstract fun commandReceiptDao(): CommandReceiptDao
    abstract fun modelMetadataDao(): ModelMetadataDao
    abstract fun homeDao(): HomeDao
    abstract fun homeRoomDao(): HomeRoomDao
    abstract fun deviceGroupDao(): DeviceGroupDao
    abstract fun iotDeviceDao(): IotDeviceDao
    abstract fun iotDeviceStateDao(): IotDeviceStateDao
    abstract fun energySampleDao(): EnergySampleDao
    abstract fun energyAggregateDao(): EnergyAggregateDao
    abstract fun automationRuleDao(): AutomationRuleDao
    abstract fun sceneDao(): SceneDao
    abstract fun executionLogDao(): ExecutionLogDao
    abstract fun aiChatDao(): AiChatDao

    companion object {
        val MIGRATION_1_2: Migration = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE paired_devices ADD COLUMN category TEXT NOT NULL DEFAULT 'TV'")
                db.execSQL("ALTER TABLE paired_devices ADD COLUMN is_favorite INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE paired_devices ADD COLUMN protocol_label TEXT NOT NULL DEFAULT 'NEC'")
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `custom_profiles` (`profile_id` TEXT NOT NULL, `name` TEXT NOT NULL, `room` TEXT NOT NULL, `category` TEXT NOT NULL, `signals_json` TEXT NOT NULL, `is_favorite` INTEGER NOT NULL DEFAULT 0, `created_at_epoch_ms` INTEGER NOT NULL, PRIMARY KEY(`profile_id`))",
                )
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `desired_states` (`device_id` INTEGER NOT NULL, `protocol` TEXT NOT NULL, `power_on` INTEGER NOT NULL, `temperature_c` INTEGER NOT NULL, `mode` TEXT NOT NULL, `fan_speed` TEXT NOT NULL, `swing` INTEGER NOT NULL, `updated_at_epoch_ms` INTEGER NOT NULL, PRIMARY KEY(`device_id`))",
                )
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `command_receipts` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `device_id` INTEGER NOT NULL, `device_name` TEXT NOT NULL, `action_label` TEXT NOT NULL, `status_label` TEXT NOT NULL, `detail` TEXT NOT NULL, `timestamp_epoch_ms` INTEGER NOT NULL)",
                )
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS `index_command_receipts_timestamp_epoch_ms` ON `command_receipts` (`timestamp_epoch_ms`)",
                )
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `model_metadata` (`model_id` TEXT NOT NULL, `file_name` TEXT NOT NULL, `file_path` TEXT NOT NULL, `size_bytes` INTEGER NOT NULL, `sha256_hex` TEXT NOT NULL, `verified_at_epoch_ms` INTEGER NOT NULL, PRIMARY KEY(`model_id`))",
                )
            }
        }

        val MIGRATION_2_3: Migration = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `homes` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `name` TEXT NOT NULL, `timezone_id` TEXT NOT NULL, `is_default` INTEGER NOT NULL, `created_at_epoch_ms` INTEGER NOT NULL)",
                )
                db.execSQL(
                    "INSERT OR IGNORE INTO `homes` (`id`, `name`, `timezone_id`, `is_default`, `created_at_epoch_ms`) VALUES (1, 'My Smart Home', 'Asia/Jakarta', 1, 0)",
                )
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `home_rooms` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `home_id` INTEGER NOT NULL, `name` TEXT NOT NULL, `sort_order` INTEGER NOT NULL)",
                )
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `device_groups` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `home_id` INTEGER NOT NULL, `name` TEXT NOT NULL, `room_name` TEXT NOT NULL, `category` TEXT NOT NULL, `member_device_ids_json` TEXT NOT NULL)",
                )
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `iot_devices` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `home_id` INTEGER NOT NULL, `external_id` TEXT NOT NULL, `name` TEXT NOT NULL, `room` TEXT NOT NULL, `brand` TEXT NOT NULL, `model` TEXT NOT NULL, `category` TEXT NOT NULL, `transport_type` TEXT NOT NULL, `protocol_version` TEXT NOT NULL, `dps_profile` TEXT NOT NULL, `ip_address` TEXT NOT NULL, `port` INTEGER NOT NULL, `credential_ref` TEXT NOT NULL, `capabilities_json` TEXT NOT NULL, `is_favorite` INTEGER NOT NULL, `app_child_lock` INTEGER NOT NULL, `physical_child_lock` INTEGER NOT NULL, `bypass_allowed_in_scenes` INTEGER NOT NULL, `cooldown_ms` INTEGER NOT NULL, `overload_threshold_watts` REAL, `overcharge_cutoff_watts` REAL, `overcharge_cutoff_minutes` INTEGER, `relay_restore_mode` TEXT NOT NULL, `led_mode` TEXT NOT NULL, `is_submeter` INTEGER NOT NULL, `is_high_risk_load` INTEGER NOT NULL, `created_at_epoch_ms` INTEGER NOT NULL)",
                )
                db.execSQL(
                    "CREATE UNIQUE INDEX IF NOT EXISTS `index_iot_devices_external_id_transport_type` ON `iot_devices` (`external_id`, `transport_type`)",
                )
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `iot_device_states` (`device_id` INTEGER NOT NULL, `online` INTEGER NOT NULL, `power_on` INTEGER, `brightness_pct` INTEGER, `color_temp_kelvin` INTEGER, `rgb_hex` TEXT, `active_power_w` REAL, `voltage_v` REAL, `current_ma` REAL, `cumulative_kwh` REAL, `power_factor` REAL, `temperature_c` REAL, `humidity_pct` REAL, `motion_detected` INTEGER, `contact_open` INTEGER, `physical_child_lock` INTEGER NOT NULL, `active_countdown_sec` INTEGER NOT NULL, `confirmation_source` TEXT NOT NULL, `last_seen_epoch_ms` INTEGER NOT NULL, `last_error` TEXT, PRIMARY KEY(`device_id`))",
                )
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `energy_samples` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `device_id` INTEGER NOT NULL, `source_key` TEXT NOT NULL, `timestamp_epoch_ms` INTEGER NOT NULL, `power_w` REAL, `voltage_v` REAL, `current_ma` REAL, `cumulative_kwh` REAL, `is_measured_cumulative` INTEGER NOT NULL)",
                )
                db.execSQL(
                    "CREATE UNIQUE INDEX IF NOT EXISTS `index_energy_samples_source_key` ON `energy_samples` (`source_key`)",
                )
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS `index_energy_samples_device_id_timestamp_epoch_ms` ON `energy_samples` (`device_id`, `timestamp_epoch_ms`)",
                )
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `energy_aggregates` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `device_id` INTEGER NOT NULL, `period_type` TEXT NOT NULL, `period_key` TEXT NOT NULL, `timezone_id` TEXT NOT NULL, `total_kwh` REAL NOT NULL, `peak_watts` REAL NOT NULL, `active_seconds` INTEGER NOT NULL, `is_estimated` INTEGER NOT NULL, `incomplete_coverage` INTEGER NOT NULL, `sample_count` INTEGER NOT NULL)",
                )
                db.execSQL(
                    "CREATE UNIQUE INDEX IF NOT EXISTS `index_energy_aggregates_device_id_period_type_period_key_timezone_id` ON `energy_aggregates` (`device_id`, `period_type`, `period_key`, `timezone_id`)",
                )
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `automation_rules` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `home_id` INTEGER NOT NULL, `name` TEXT NOT NULL, `rule_type` TEXT NOT NULL, `enabled` INTEGER NOT NULL, `hour` INTEGER NOT NULL, `minute` INTEGER NOT NULL, `days_of_week_mask` INTEGER NOT NULL, `duration_minutes` INTEGER NOT NULL, `threshold_watts` REAL, `below_watts_duration_minutes` INTEGER NOT NULL, `timezone_id` TEXT NOT NULL, `missed_run_policy` TEXT NOT NULL, `execution_owner` TEXT NOT NULL, `cooldown_seconds` INTEGER NOT NULL, `actions_json` TEXT NOT NULL, `last_run_epoch_ms` INTEGER NOT NULL, `last_outcome` TEXT NOT NULL)",
                )
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `scenes` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `home_id` INTEGER NOT NULL, `name` TEXT NOT NULL, `icon_tag` TEXT NOT NULL, `actions_json` TEXT NOT NULL, `last_triggered_epoch_ms` INTEGER NOT NULL)",
                )
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `execution_logs` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `execution_id` TEXT NOT NULL, `source` TEXT NOT NULL, `target_summary` TEXT NOT NULL, `action_summary` TEXT NOT NULL, `status` TEXT NOT NULL, `detail` TEXT NOT NULL, `timestamp_epoch_ms` INTEGER NOT NULL)",
                )
                db.execSQL(
                    "CREATE UNIQUE INDEX IF NOT EXISTS `index_execution_logs_execution_id` ON `execution_logs` (`execution_id`)",
                )
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS `index_execution_logs_timestamp_epoch_ms` ON `execution_logs` (`timestamp_epoch_ms`)",
                )
            }
        }

        val MIGRATION_3_4: Migration = object : Migration(3, 4) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE desired_states ADD COLUMN horizontal_swing INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE desired_states ADD COLUMN airflow_direction TEXT NOT NULL DEFAULT 'AUTO'")
                db.execSQL("ALTER TABLE desired_states ADD COLUMN timer_minutes INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE desired_states ADD COLUMN sleep_mode INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE desired_states ADD COLUMN turbo_mode INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE desired_states ADD COLUMN eco_mode INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE desired_states ADD COLUMN quiet_mode INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE desired_states ADD COLUMN display_led_on INTEGER NOT NULL DEFAULT 1")
                db.execSQL("ALTER TABLE desired_states ADD COLUMN last_commanded_summary TEXT NOT NULL DEFAULT ''")
            }
        }

        val MIGRATION_4_5: Migration = object : Migration(4, 5) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE iot_device_states ADD COLUMN fault_code INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE automation_rules ADD COLUMN end_hour INTEGER NOT NULL DEFAULT 23")
                db.execSQL("ALTER TABLE automation_rules ADD COLUMN end_minute INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE automation_rules ADD COLUMN solar_event TEXT")
                db.execSQL("ALTER TABLE automation_rules ADD COLUMN solar_offset_minutes INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE automation_rules ADD COLUMN circulate_on_minutes INTEGER NOT NULL DEFAULT 15")
                db.execSQL("ALTER TABLE automation_rules ADD COLUMN circulate_off_minutes INTEGER NOT NULL DEFAULT 15")
                db.execSQL("ALTER TABLE automation_rules ADD COLUMN inching_seconds INTEGER NOT NULL DEFAULT 60")
                db.execSQL("ALTER TABLE automation_rules ADD COLUMN condition_logic TEXT NOT NULL DEFAULT 'ALL_AND'")
                db.execSQL("ALTER TABLE automation_rules ADD COLUMN conditions_json TEXT NOT NULL DEFAULT '[]'")
                db.execSQL("ALTER TABLE automation_rules ADD COLUMN trigger_device_id TEXT")
                db.execSQL("ALTER TABLE automation_rules ADD COLUMN trigger_metric TEXT")
                db.execSQL("ALTER TABLE automation_rules ADD COLUMN trigger_threshold REAL")
            }
        }

        val MIGRATION_5_6: Migration = object : Migration(5, 6) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `ai_sessions` (
                        `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        `title` TEXT NOT NULL,
                        `created_at_epoch_ms` INTEGER NOT NULL,
                        `updated_at_epoch_ms` INTEGER NOT NULL
                    )
                    """.trimIndent(),
                )
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `ai_messages` (
                        `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        `session_id` INTEGER NOT NULL,
                        `from_user` INTEGER NOT NULL,
                        `text` TEXT NOT NULL,
                        `tool_results_json` TEXT NOT NULL,
                        `origin_prompt` TEXT NOT NULL,
                        `timestamp_epoch_ms` INTEGER NOT NULL
                    )
                    """.trimIndent(),
                )
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS `index_ai_messages_session_id_timestamp_epoch_ms` ON `ai_messages` (`session_id`, `timestamp_epoch_ms`)",
                )
            }
        }

        val MIGRATION_6_7: Migration = object : Migration(6, 7) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE iot_devices ADD COLUMN catalog_profile_key TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE iot_devices ADD COLUMN schema_json TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE iot_devices ADD COLUMN protocol_family TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE iot_devices ADD COLUMN gateway_required INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE iot_devices ADD COLUMN requires_high_risk_confirm INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE iot_device_states ADD COLUMN cover_position_pct INTEGER")
                db.execSQL("ALTER TABLE iot_device_states ADD COLUMN dynamic_dp_values_json TEXT NOT NULL DEFAULT '{}'")
            }
        }

        @Volatile
        private var instance: RemotePlusDatabase? = null

        fun getInstance(context: Context): RemotePlusDatabase {
            return instance ?: synchronized(this) {
                instance ?: Room.databaseBuilder(
                    context.applicationContext,
                    RemotePlusDatabase::class.java,
                    "remoteplus.db",
                ).addMigrations(
                    MIGRATION_1_2,
                    MIGRATION_2_3,
                    MIGRATION_3_4,
                    MIGRATION_4_5,
                    MIGRATION_5_6,
                    MIGRATION_6_7,
                )
                    .addCallback(
                        object : Callback() {
                            override fun onCreate(db: SupportSQLiteDatabase) {
                                super.onCreate(db)
                                db.execSQL(
                                    "INSERT OR IGNORE INTO `homes` (`id`, `name`, `timezone_id`, `is_default`, `created_at_epoch_ms`) VALUES (1, 'My Smart Home', 'Asia/Jakarta', 1, 0)",
                                )
                            }
                        },
                    )
                    .build()
                    .also { instance = it }
            }
        }
    }
}
