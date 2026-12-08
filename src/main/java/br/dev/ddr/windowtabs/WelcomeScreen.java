package br.dev.ddr.windowtabs;

import com.intellij.openapi.wm.impl.welcomeScreen.WelcomeFrame;

/**
 * Brings the Welcome screen back. Kotlin can only reach the platform's call through WelcomeFrame's companion object;
 * Java calls the static method itself, which a test can then watch, as the platform skips the call in unit-test mode.
 * An interface, so there is no constructor to leave untested.
 */
public interface WelcomeScreen {
    static void showIfNoProjectOpened() {
        WelcomeFrame.showIfNoProjectOpened();
    }
}
