package pl.sportfamily.app.data

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

@Database(
    entities = [
        Child::class, Person::class, EventEntity::class, EventChild::class, EventException::class,
        ChecklistItem::class, ChecklistCheck::class, TaskEntity::class, SchoolDayOff::class,
        EventDayRule::class, OccurrenceOverride::class, EventPerson::class, HiddenLesson::class, ShoppingItem::class, CustomProduct::class,
    ],
    version = 14,
    exportSchema = true,
)
abstract class AppDatabase : RoomDatabase() {
    abstract fun dao(): PlannerDao

    companion object {
        fun create(context: Context): AppDatabase =
            Room.databaseBuilder(context, AppDatabase::class.java, "sportfamily.db")
                .addMigrations(MIGRATION_1_2, MIGRATION_2_3, MIGRATION_3_4, MIGRATION_4_5, MIGRATION_5_6, MIGRATION_6_7, MIGRATION_7_8, MIGRATION_8_9, MIGRATION_9_10, MIGRATION_10_11, MIGRATION_11_12, MIGRATION_12_13, MIGRATION_13_14)
                .build()

        /** v0.8: znacznik importu planu. Dane użytkownika zostają. */
        val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE events ADD COLUMN importTag TEXT")
            }
        }

        /** v0.37: lista zakupów i własne produkty (nowe tabele, dane użytkownika zostają). */
        val MIGRATION_13_14 = object : Migration(13, 14) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("CREATE TABLE IF NOT EXISTS `shopping_items` (`name` TEXT NOT NULL, `amount` TEXT NOT NULL, `bought` INTEGER NOT NULL, PRIMARY KEY(`name`))")
                db.execSQL("CREATE TABLE IF NOT EXISTS `shopping_products` (`name` TEXT NOT NULL, `symbol` TEXT NOT NULL, PRIMARY KEY(`name`))")
            }
        }

        /** v0.11: godziny i osoby osobno dla dni tygodnia oraz zmiany pojedynczych terminów. */
        /** v0.35: lekcje, na które dziecko nie chodzi (nowa tabela, dane użytkownika zostają). */
        val MIGRATION_12_13 = object : Migration(12, 13) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("CREATE TABLE IF NOT EXISTS `hidden_lessons` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `childId` INTEGER NOT NULL, `kind` TEXT NOT NULL, `subject` TEXT NOT NULL, `weekday` INTEGER NOT NULL, `number` INTEGER NOT NULL, `day` INTEGER NOT NULL, FOREIGN KEY(`childId`) REFERENCES `children`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE )")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_hidden_lessons_childId` ON `hidden_lessons` (`childId`)")
            }
        }

        /** v0.24: osoby wożące dzielą się na rodzinę i spoza rodziny. */
        val MIGRATION_11_12 = object : Migration(11, 12) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE persons ADD COLUMN isFamily INTEGER NOT NULL DEFAULT 1")
            }
        }

        /** v0.23: domownicy (dorośli) mają kolor jak dzieci. */
        val MIGRATION_10_11 = object : Migration(10, 11) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE persons ADD COLUMN colorArgb INTEGER NOT NULL DEFAULT -7704377")
            }
        }

        /** v0.23: dorośli uczestnicy wydarzeń (kolizje osób) i wyłączanie kolizji dla pojedynczego terminu. */
        val MIGRATION_9_10 = object : Migration(9, 10) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("CREATE TABLE IF NOT EXISTS `event_persons` (`eventId` INTEGER NOT NULL, `personId` INTEGER NOT NULL, PRIMARY KEY(`eventId`, `personId`), FOREIGN KEY(`eventId`) REFERENCES `events`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE , FOREIGN KEY(`personId`) REFERENCES `persons`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE )")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_event_persons_personId` ON `event_persons` (`personId`)")
                db.execSQL("ALTER TABLE occurrence_overrides ADD COLUMN skipPeopleConflicts INTEGER NOT NULL DEFAULT 0")
            }
        }

        /** v0.19: ikona wybrana ręcznie, niezależna od nazwy zajęć. */
        val MIGRATION_8_9 = object : Migration(8, 9) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE events ADD COLUMN iconKey TEXT")
            }
        }

        /** v0.14: transport "nie dotyczy" dla serii i pojedynczego terminu. */
        val MIGRATION_7_8 = object : Migration(7, 8) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE events ADD COLUMN noTransport INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE occurrence_overrides ADD COLUMN noTransport INTEGER")
            }
        }

        /** v0.13: trener (imię i telefon) w wydarzeniu. */
        val MIGRATION_6_7 = object : Migration(6, 7) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE events ADD COLUMN coachName TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE events ADD COLUMN coachPhone TEXT NOT NULL DEFAULT ''")
            }
        }

        /** v0.12: pole "Zabierz też" w wydarzeniu i w zmianie pojedynczego terminu. */
        val MIGRATION_5_6 = object : Migration(5, 6) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE events ADD COLUMN alsoTake TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE occurrence_overrides ADD COLUMN alsoTake TEXT")
            }
        }

        val MIGRATION_4_5 = object : Migration(4, 5) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("CREATE TABLE IF NOT EXISTS `event_day_rules` (`eventId` INTEGER NOT NULL, `weekday` INTEGER NOT NULL, `startMinute` INTEGER, `endMinute` INTEGER, `dropOffPersonId` INTEGER, `pickUpPersonId` INTEGER, PRIMARY KEY(`eventId`, `weekday`), FOREIGN KEY(`eventId`) REFERENCES `events`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE )")
                db.execSQL("CREATE TABLE IF NOT EXISTS `occurrence_overrides` (`eventId` INTEGER NOT NULL, `day` INTEGER NOT NULL, `startMinute` INTEGER, `endMinute` INTEGER, `dropOffPersonId` INTEGER, `pickUpPersonId` INTEGER, PRIMARY KEY(`eventId`, `day`), FOREIGN KEY(`eventId`) REFERENCES `events`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE )")
            }
        }

        /** v0.10: powtarzanie co N tygodni i telefon osoby. */
        val MIGRATION_3_4 = object : Migration(3, 4) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE events ADD COLUMN repeatEveryWeeks INTEGER NOT NULL DEFAULT 1")
                db.execSQL("ALTER TABLE persons ADD COLUMN phone TEXT NOT NULL DEFAULT ''")
            }
        }

        /** v0.9: dni wolne od lekcji dodane ręcznie. */
        val MIGRATION_2_3 = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("CREATE TABLE IF NOT EXISTS `school_days_off` (`day` INTEGER NOT NULL, `label` TEXT NOT NULL, PRIMARY KEY(`day`))")
            }
        }
    }
}
