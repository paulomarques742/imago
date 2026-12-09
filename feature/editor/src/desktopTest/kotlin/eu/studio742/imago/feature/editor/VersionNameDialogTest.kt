package eu.studio742.imago.feature.editor

import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.test.*
import org.junit.Assert.assertEquals
import org.junit.Test

@OptIn(ExperimentalTestApi::class)
class VersionNameDialogTest {
    @Test fun typingReplacesTheNameItOpensWith() = runComposeUiTest {
        var saved: String? = null
        setContent {
            MaterialTheme {
                VersionNameDialog(
                    title = "Rename",
                    initialName = "Before reset",
                    confirmLabel = "Save",
                    onDismiss = {},
                    onConfirm = { saved = it },
                )
            }
        }
        onNodeWithText("Before reset").assertIsFocused().performTextInput("Bright")
        onNodeWithText("Save").performClick()
        assertEquals("Bright", saved)
    }

    @Test fun keepingTheSuggestedNameSavesIt() = runComposeUiTest {
        var saved: String? = null
        setContent {
            MaterialTheme {
                VersionNameDialog("New version", "Version 2", "Create", onDismiss = {}, onConfirm = { saved = it })
            }
        }
        onNodeWithText("Create").performClick()
        assertEquals("Version 2", saved)
    }
}
