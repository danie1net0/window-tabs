package br.dev.ddr.windowtabs

import com.intellij.openapi.wm.impl.welcomeScreen.WelcomeFrame
import org.mockito.MockedStatic
import org.mockito.Mockito.mockStatic

class WelcomeScreenTest : WindowTabsTestCase() {
    fun `test asks the platform for the Welcome screen`() {
        mockStatic(WelcomeFrame::class.java).use { welcome: MockedStatic<WelcomeFrame> ->
            WelcomeScreen.showIfNoProjectOpened()

            welcome.verify(welcomeShown)
        }
    }
}

/**
 * The platform's static call, by reflection: Kotlin would go through the companion object, which the static mock
 * misses. A value rather than a lambda in each test, as JUnit 3 would take a test's lambda for another test.
 */
val welcomeShown: MockedStatic.Verification =
    MockedStatic.Verification { WelcomeFrame::class.java.getMethod("showIfNoProjectOpened").invoke(null) }
