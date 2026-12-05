package com.alumnioffice.kengeri.data

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

@Database(
    entities = [
        Department::class, Alumni::class, EndowmentFund::class, Contribution::class,
        Disbursement::class, AlumniEvent::class, Rsvp::class, Opportunity::class,
        NewsPost::class, WishLog::class, ActivityReport::class, EventItem::class,
    ],
    version = 3,
    exportSchema = false,
)
abstract class AppDatabase : RoomDatabase() {
    abstract fun departments(): DepartmentDao
    abstract fun alumni(): AlumniDao
    abstract fun funds(): FundDao
    abstract fun events(): EventDao
    abstract fun community(): CommunityDao
    abstract fun wishes(): WishDao
    abstract fun reports(): ReportDao
    abstract fun eventItems(): EventItemDao

    companion object {
        fun build(context: Context): AppDatabase =
            Room.databaseBuilder(context, AppDatabase::class.java, "alumni_office.db")
                .addMigrations(MIGRATION_1_2, MIGRATION_2_3)
                .build()

        /** v3 adds event management items (registrations, budget, resources, tasks, agenda, files, feedback) and alumni photos. */
        val MIGRATION_2_3 = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("CREATE TABLE IF NOT EXISTS `event_items` (`id` TEXT NOT NULL,`eventId` TEXT NOT NULL,`kind` TEXT NOT NULL,`title` TEXT NOT NULL,`person` TEXT NOT NULL,`email` TEXT NOT NULL,`phone` TEXT NOT NULL,`alumniId` TEXT NOT NULL,`category` TEXT NOT NULL,`status` TEXT NOT NULL,`amount` REAL NOT NULL,`amount2` REAL NOT NULL,`date` TEXT NOT NULL,`time` TEXT NOT NULL,`endTime` TEXT NOT NULL,`sortOrder` INTEGER NOT NULL,`code` TEXT NOT NULL,`notes` TEXT NOT NULL,`file` TEXT NOT NULL,`data` TEXT NOT NULL,`updatedAt` INTEGER NOT NULL,`deleted` INTEGER NOT NULL,PRIMARY KEY(`id`))")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_event_items_eventId` ON `event_items` (`eventId`)")
                db.execSQL("ALTER TABLE `alumni` ADD COLUMN `photo` TEXT NOT NULL DEFAULT ''")
            }
        }

        /** v2 adds activity reports. */
        val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("CREATE TABLE IF NOT EXISTS `reports` (`id` TEXT NOT NULL,`eventId` TEXT NOT NULL,`institution` TEXT NOT NULL,`school` TEXT NOT NULL,`department` TEXT NOT NULL,`activityType` TEXT NOT NULL,`title` TEXT NOT NULL,`dates` TEXT NOT NULL,`time` TEXT NOT NULL,`venue` TEXT NOT NULL,`collaboration` TEXT NOT NULL,`speakersJson` TEXT NOT NULL,`participantType` TEXT NOT NULL,`participantCount` TEXT NOT NULL,`highlights` TEXT NOT NULL,`takeaways` TEXT NOT NULL,`summary` TEXT NOT NULL,`followUp` TEXT NOT NULL,`organiserName` TEXT NOT NULL,`organiserDesignation` TEXT NOT NULL,`photos` TEXT NOT NULL,`attendanceTitle` TEXT NOT NULL,`attendanceJson` TEXT NOT NULL,`driveFileId` TEXT NOT NULL,`driveSavedAt` INTEGER NOT NULL,`updatedAt` INTEGER NOT NULL,`deleted` INTEGER NOT NULL,PRIMARY KEY(`id`))")
            }
        }
    }
}

/**
 * Starter departments. They use fixed ids so two phones that both seed them
 * don't end up with duplicates after a Drive sync. Edit, rename or add
 * departments from the Alumni tab to match the campus.
 */
val SEED_DEPARTMENTS = listOf(
    Department("dept-cse", "Computer Science & Engineering", "School of Engineering & Technology", 0),
    Department("dept-aiml", "Artificial Intelligence & Machine Learning", "School of Engineering & Technology", 0),
    Department("dept-ece", "Electronics & Communication Engineering", "School of Engineering & Technology", 0),
    Department("dept-eee", "Electrical & Electronics Engineering", "School of Engineering & Technology", 0),
    Department("dept-mech", "Mechanical & Automobile Engineering", "School of Engineering & Technology", 0),
    Department("dept-civil", "Civil Engineering", "School of Engineering & Technology", 0),
    Department("dept-sh", "Sciences & Humanities", "School of Engineering & Technology", 0),
    Department("dept-bm", "Business & Management", "School of Business & Management", 0),
    Department("dept-arch", "Architecture", "School of Architecture", 0),
    Department("dept-psy", "Psychology", "School of Psychological Sciences", 0),
    Department("dept-other", "Other", "", 0),
)
