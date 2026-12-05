package com.alumnioffice.kengeri.data

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase

@Database(
    entities = [
        Department::class, Alumni::class, EndowmentFund::class, Contribution::class,
        Disbursement::class, AlumniEvent::class, Rsvp::class, Opportunity::class,
        NewsPost::class, WishLog::class,
    ],
    version = 1,
    exportSchema = false,
)
abstract class AppDatabase : RoomDatabase() {
    abstract fun departments(): DepartmentDao
    abstract fun alumni(): AlumniDao
    abstract fun funds(): FundDao
    abstract fun events(): EventDao
    abstract fun community(): CommunityDao
    abstract fun wishes(): WishDao

    companion object {
        fun build(context: Context): AppDatabase =
            Room.databaseBuilder(context, AppDatabase::class.java, "alumni_office.db").build()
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
