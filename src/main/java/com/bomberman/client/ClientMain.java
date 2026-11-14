package com.bomberman.client;

import com.bomberman.client.ui.MainFrame;
import com.bomberman.client.ui.Theme;

import javax.swing.*;

/**
 * GUI entry point for Bomberman cross-platform Java client (Windows & macOS).
 */
public final class ClientMain {
    public static void main(String[] args) {
        // Better macOS desktop integration when running on macOS
        System.setProperty("apple.awt.application.name", "Bomberman Network");
        SwingUtilities.invokeLater(() -> {
            Theme.applyGlobalLookAndFeel();
            MainFrame frame = new MainFrame();
            frame.setVisible(true);
        });
    }
}
