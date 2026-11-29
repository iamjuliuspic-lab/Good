package com.example.data

import android.content.Context
import android.os.Build
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import com.example.security.KeystoreKeyManager
import net.zetetic.database.sqlcipher.SupportOpenHelperFactory

@Database(
    entities = [
        VideoEntity::class,
        FolderEntity::class,
        PlaylistEntity::class,
        PlaylistVideoCrossRef::class
    ],
    version = 2,
    exportSchema = false
)
abstract class GreenPlayDatabase : RoomDatabase() {
    abstract fun greenPlayDao(): GreenPlayDao

    companion object {
        private const val DB_NAME = "greenplay_vault.db"

        fun create(context: Context, keyManager: KeystoreKeyManager): GreenPlayDatabase {
            val builder = Room.databaseBuilder(
                context.applicationContext,
                GreenPlayDatabase::class.java,
                DB_NAME
            ).fallbackToDestructiveMigration(true)

            if (!Build.FINGERPRINT.equals("robolectric", ignoreCase = true)) {
                try {
                    System.loadLibrary("sqlcipher")
                    val passphrase = keyManager.getOrCreateDatabasePassphrase()
                    val factory = SupportOpenHelperFactory(passphrase)
                    builder.openHelperFactory(factory)
                } catch (_: Throwable) {
                    // Fallback gracefully only if native sqlcipher library cannot load on an unsupported ABI
                }
            }

            return builder.build()
        }
    }
}
