package eu.kanade.tachiyomi.data.sync.service

import io.kotest.matchers.nulls.shouldBeNull
import io.kotest.matchers.nulls.shouldNotBeNull
import io.kotest.matchers.shouldBe
import org.junit.jupiter.api.Test
import java.io.StringReader

class GoogleDriveServiceTest {

    @Test
    fun `parseGoogleClientSecrets returns secrets when installed client credentials exist`() {
        val json = """
            {
              "installed": {
                "client_id": "test-client-id.apps.googleusercontent.com",
                "client_secret": "test-client-secret",
                "redirect_uris": ["eu.kanade.google.oauth:/oauth2redirect"]
              }
            }
        """.trimIndent()

        val secrets = parseGoogleClientSecrets(StringReader(json))
        secrets.shouldNotBeNull()
        secrets.installed.clientId shouldBe "test-client-id.apps.googleusercontent.com"
        secrets.installed.clientSecret shouldBe "test-client-secret"
    }

    @Test
    fun `parseGoogleClientSecrets returns null when json is empty or lacks installed credentials`() {
        parseGoogleClientSecrets(StringReader("")).shouldBeNull()
        parseGoogleClientSecrets(StringReader("{}")).shouldBeNull()
        parseGoogleClientSecrets(
            StringReader("""{"installed":{"client_id":"","client_secret":"abc"}}"""),
        ).shouldBeNull()
        parseGoogleClientSecrets(
            StringReader("""{"installed":{"client_id":"abc","client_secret":""}}"""),
        ).shouldBeNull()
    }
}
