package com.example

import android.content.Context
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.test.core.app.ApplicationProvider
import com.example.data.local.ContinueWatchingEntity
import com.example.data.local.ScarletDao
import com.example.data.local.WatchlistEntity
import com.example.data.remote.ApiResponseParser
import com.example.data.remote.ScarletProxyApi
import com.example.data.repository.ProxyNotConfiguredException
import com.example.data.repository.StreamingRepository
import com.example.data.repository.UserDataRepository
import com.example.di.ServiceLocator
import com.example.domain.model.HomeSectionType
import com.example.domain.model.UiState
import com.example.ui.viewmodel.DetailsViewModel
import com.google.firebase.FirebaseApp
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.runTest
import okhttp3.ResponseBody
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import retrofit2.Response
import java.net.UnknownHostException

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class ExampleRobolectricTest {

    @get:Rule
    val composeRule = createAndroidComposeRule<MainActivity>()

    private val parser = ApiResponseParser()

    @Test
    fun `app name and fallback firebase initialization succeed`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        assertEquals("Scarlet", context.getString(R.string.app_name))
        val app = ScarletMainApp.ensureFirebaseInitialized(context)
        assertTrue("FirebaseApp must initialize safely", app != null && FirebaseApp.getApps(context).isNotEmpty())
        val firestore = ServiceLocator.provideFirestore(context)
        assertTrue(firestore.app != null)
    }

    @Test
    fun `main activity launches directly into home shell without login`() {
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("nav_home").assertIsDisplayed()
        composeRule.onNodeWithTag("nav_movies").assertIsDisplayed()
        composeRule.onNodeWithTag("nav_tv_shows").assertIsDisplayed()
        composeRule.onNodeWithTag("nav_search").assertIsDisplayed()
        composeRule.onNodeWithTag("nav_profile").assertIsDisplayed()
    }

    @Test
    fun `parser enforces release gating and strips literal null JSON values`() {
        val sampleJson = """
            {
              "hero": [
                {
                  "id": "m1",
                  "title": "Crimson Echo",
                  "poster": "https://img.test/p1.jpg",
                  "backdrop": null,
                  "releaseDate": "2024-06-01",
                  "rating": 8.4
                },
                {
                  "id": "m_future",
                  "title": "Future Horizon",
                  "poster": "https://img.test/p2.jpg",
                  "upcoming": true
                }
              ],
              "latestMovies": [
                {
                  "id": "m1",
                  "title": "Crimson Echo",
                  "poster": "https://img.test/p1.jpg",
                  "backdrop": "null",
                  "releaseDate": "2024-06-01"
                },
                {
                  "id": "m_future",
                  "title": "Future Horizon",
                  "poster": "https://img.test/p2.jpg",
                  "upcoming": true
                }
              ]
            }
        """.trimIndent()

        val feed = parser.parseHomeFeed(sampleJson)
        assertEquals(listOf("m1"), feed.heroBanners.map { it.id })
        assertNull(feed.heroBanners.first().backdropUrl)

        val latest = feed.sections.first { it.type == HomeSectionType.LATEST_MOVIES }
        assertEquals(listOf("m1"), latest.items.map { it.id })
        assertNull(latest.items.first().backdropUrl)

        val upcoming = feed.sections.first { it.type == HomeSectionType.UPCOMING_MOVIES }
        assertEquals(listOf("m_future"), upcoming.items.map { it.id })
    }

    @Test
    fun `parser handles null trailer and root array catalog payloads cleanly`() {
        val detailsJson = """
            {
              "detail": {
                "id": "mv_42",
                "title": "Scarlet Night",
                "poster": "https://img.test/poster.jpg",
                "backdrop": null,
                "trailer": null,
                "sources": [
                  {
                    "id": "s1",
                    "name": "Server 1080p",
                    "url": "/api/mb-stream?id=42",
                    "downloadUrl": null
                  }
                ]
              }
            }
        """.trimIndent()

        val details = parser.parseDetails(detailsJson, "https://proxy.example.workers.dev", "mv_42")
        assertNull(details.trailerUrl)
        assertEquals("https://img.test/poster.jpg", details.backdropUrl)
        assertEquals(1, details.sources.size)
        assertNull(details.sources.first().downloadUrl)

        val catalogArr = """[{"id":"c1","title":"Root Item","poster":"https://img.test/c1.jpg"}]"""
        val catalog = parser.parseCatalogItems(catalogArr)
        assertEquals(1, catalog.size)
        assertEquals("c1", catalog.first().id)
    }

    @Test(expected = IllegalStateException::class)
    fun `parser rejects blank body with descriptive exception`() {
        parser.parseHomeFeed("   ")
    }

    @Test
    fun `streaming repository handles offline and invalid proxy cleanly`() = runTest {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val db = ServiceLocator.provideFirestore(context)
        val userRepo = UserDataRepository(db = db, dao = FakeScarletDao(), deviceId = "dev_test12345678")

        val offlineApi = object : ScarletProxyApi {
            override suspend fun getRaw(url: String, clientHeader: String): Response<ResponseBody> {
                throw UnknownHostException("Unable to resolve host")
            }
        }
        val repo = StreamingRepository(offlineApi, parser, userRepo)

        val badProxy = repo.fetchHomeFeed("not-a-url", null)
        assertTrue(badProxy.exceptionOrNull() is ProxyNotConfiguredException)

        val offline = repo.fetchHomeFeed("https://proxy.example.workers.dev", null)
        assertTrue(offline.isFailure)
        assertTrue(offline.exceptionOrNull()?.message?.contains("internet", ignoreCase = true) == true)
    }

    @Test
    fun `details viewmodel guards blank media id without crashing`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val db = ServiceLocator.provideFirestore(context)
        val userRepo = UserDataRepository(db = db, dao = FakeScarletDao(), deviceId = "dev_test12345678")
        val repo = StreamingRepository(ServiceLocator.provideProxyApi(), parser, userRepo)
        val vm = DetailsViewModel(
            streamingRepository = repo,
            userDataRepository = userRepo,
            mediaId = "",
            titleHint = ""
        )
        assertTrue(vm.detailsState.value is UiState.Error)
    }
}

private class FakeScarletDao : ScarletDao {
    private val watchlist = MutableStateFlow<List<WatchlistEntity>>(emptyList())
    private val cw = MutableStateFlow<List<ContinueWatchingEntity>>(emptyList())

    override fun observeWatchlist(): Flow<List<WatchlistEntity>> = watchlist
    override suspend fun upsertWatchlist(entity: WatchlistEntity) {}
    override suspend fun deleteWatchlist(docId: String) {}
    override fun observeContinueWatching(): Flow<List<ContinueWatchingEntity>> = cw
    override suspend fun upsertContinueWatching(entity: ContinueWatchingEntity) {}
    override suspend fun deleteContinueWatching(docId: String) {}
}
