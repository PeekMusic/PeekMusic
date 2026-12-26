/*
 * PeekMusic, a fork of Metrolist (C) 2026
 * Licensed under GPL-3.0 | See git history for contributors
 */

package com.metrolist.shared.peek

import com.metrolist.shared.settings.Settings
import com.russhwolf.settings.MapSettings
import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.http.HttpStatusCode
import kotlinx.coroutines.test.runTest
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class PeekCompanionAccountTest {
    private lateinit var previousSettings: Settings
    private val settings get() = Settings.shared

    @BeforeTest
    fun pair() {
        previousSettings = Settings.shared
        Settings.replaceSharedForTest(Settings(MapSettings()))
        settings.peekCompanionToken = "token"
        settings.peekCompanionUsername = "mira"
        settings.peekCompanionScopes = "ratings"
        settings.peekCompanionHistoryCursor = 3L
    }

    @AfterTest
    fun restore() = Settings.replaceSharedForTest(previousSettings)

    private fun answering(
        status: HttpStatusCode = HttpStatusCode.OK,
        whileAsking: () -> Unit = {},
        body: String,
    ) = PeekCompanionApi(
        HttpClient(
            MockEngine {
                whileAsking()
                respond(body, status)
            },
        ),
        "https://companion.test",
    )

    private fun me(vararg scopes: String) =
        """{"success":true,"data":{"username":"mira","scopes":[${scopes.joinToString(",") { "\"$it\"" }}]}}"""

    private suspend fun refresh(api: PeekCompanionApi) = PeekCompanion.refreshAccount(api) { 42L }

    @Test
    fun newPermissionArrives() =
        runTest {
            assertTrue(refresh(answering(body = me("ratings", "friends"))))
            assertEquals("ratings,friends", settings.peekCompanionScopes)
            assertEquals(true, PeekCompanion.account.value?.seesFriends)
            assertEquals(3L, settings.peekCompanionHistoryCursor)
        }

    @Test
    fun lostPermissionGoesAway() =
        runTest {
            refresh(answering(body = me("ratings", "friends")))
            assertTrue(refresh(answering(body = me("history"))))
            assertEquals("history", settings.peekCompanionScopes)
            assertEquals(false, PeekCompanion.account.value?.seesFriends)
            assertEquals(false, PeekCompanion.account.value?.canRate)
        }

    @Test
    fun historyStartsWithTheNextPlay() =
        runTest {
            assertTrue(refresh(answering(body = me("ratings", "history"))))
            assertEquals(42L, settings.peekCompanionHistoryCursor)
            settings.peekCompanionHistoryCursor = 50L
            refresh(answering(body = me("ratings", "history", "friends")))
            assertEquals(50L, settings.peekCompanionHistoryCursor, "Plays still to be sent are kept")
        }

    @Test
    fun errorsKeepWhatIsStored() =
        runTest {
            assertFalse(refresh(answering(HttpStatusCode.ServiceUnavailable, body = "")))
            assertFalse(refresh(answering(body = "<html>")))
            assertFalse(refresh(PeekCompanionApi(HttpClient(MockEngine { error("offline") }), "https://companion.test")))
            assertEquals("token", settings.peekCompanionToken)
            assertEquals("ratings", settings.peekCompanionScopes)
        }

    @Test
    fun removedDeviceIsForgotten() =
        runTest {
            refresh(answering(HttpStatusCode.Unauthorized, body = """{"success":false,"error":"gone"}"""))
            assertEquals("", settings.peekCompanionToken)
            assertNull(PeekCompanion.account.value)
        }

    @Test
    fun answerForAnotherPairingIsIgnored() =
        runTest {
            assertTrue(refresh(answering(whileAsking = { settings.peekCompanionToken = "other" }, body = me("ratings", "friends"))))
            assertEquals("ratings", settings.peekCompanionScopes)
        }
}
