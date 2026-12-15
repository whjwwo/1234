package com.pixivradar.app

import android.app.Application
import com.pixivradar.app.data.BackupManager
import com.pixivradar.app.data.RadarDatabase
import com.pixivradar.app.engine.DiscoveryEngine
import com.pixivradar.app.engine.MicroMemoryModel
import com.pixivradar.app.pixiv.DanbooruClient
import com.pixivradar.app.pixiv.GelbooruClient
import com.pixivradar.app.pixiv.ImageArtistSearchClient
import com.pixivradar.app.pixiv.PixivApiClient
import com.pixivradar.app.pixiv.PixivAuthManager

class PixivRadarApp : Application() {

    lateinit var database: RadarDatabase
        private set

    lateinit var authManager: PixivAuthManager
        private set

    lateinit var apiClient: PixivApiClient
        private set

    lateinit var gelbooruClient: GelbooruClient
        private set

    lateinit var danbooruClient: DanbooruClient
        private set

    lateinit var microMemoryModel: MicroMemoryModel
        private set

    lateinit var discoveryEngine: DiscoveryEngine
        private set

    lateinit var imageArtistSearchClient: ImageArtistSearchClient
        private set

    lateinit var backupManager: BackupManager
        private set

    override fun onCreate() {
        super.onCreate()
        database = RadarDatabase.getInstance(this)
        authManager = PixivAuthManager(this)
        apiClient = PixivApiClient(this, authManager)
        gelbooruClient = GelbooruClient(this, apiClient)
        danbooruClient = DanbooruClient(apiClient, gelbooruClient)
        microMemoryModel = MicroMemoryModel(database.radarDao())
        discoveryEngine = DiscoveryEngine(apiClient, danbooruClient, database.radarDao(), microMemoryModel)
        imageArtistSearchClient = ImageArtistSearchClient(this, apiClient, danbooruClient)
        backupManager = BackupManager(database.radarDao())
    }
}
