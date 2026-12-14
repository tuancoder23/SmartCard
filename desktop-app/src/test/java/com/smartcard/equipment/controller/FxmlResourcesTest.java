package com.smartcard.equipment.controller;

import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import java.io.InputStream;
import javax.xml.parsers.DocumentBuilderFactory;
import org.junit.jupiter.api.Test;

class FxmlResourcesTest {
    @Test
    void task08ScreensAreWellFormedXml() {
        for (String resource : new String[] {"/fxml/login.fxml", "/fxml/dashboard.fxml",
                "/fxml/management.fxml"}) {
            assertDoesNotThrow(() -> {
                try (InputStream input = getClass().getResourceAsStream(resource)) {
                    assertNotNull(input, resource);
                    DocumentBuilderFactory.newInstance().newDocumentBuilder().parse(input);
                }
            });
        }
    }
}
