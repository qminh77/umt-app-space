package com.example.csvc_umt

import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.test.junit4.StateRestorationTester
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import com.example.csvc_umt.app.AccessStatus
import com.example.csvc_umt.app.AppState
import com.example.csvc_umt.app.UmtSpaceNavigation
import com.example.csvc_umt.core.permission.PermissionPolicy
import com.example.csvc_umt.core.ui.UmtSpaceTheme
import org.junit.Rule
import org.junit.Test

class NavigationTest {
    @get:Rule val compose = createComposeRule()

    @Test
    fun signedOutHidesPrivateRoutesAndRestoresAccountTab() {
        val restoration = StateRestorationTester(compose)
        restoration.setContent {
            UmtSpaceTheme {
                UmtSpaceNavigation(
                    AppState(),
                    { androidx.compose.material3.Text("Tài khoản") },
                    {},
                    {},
                ) {}
            }
        }
        compose.onNodeWithTag("nav_rooms").assertDoesNotExist()
        compose.onNodeWithTag("nav_requests").assertDoesNotExist()
        compose.onNodeWithTag("nav_operations").assertDoesNotExist()
        compose.onNodeWithTag("nav_account").performClick()
        compose.onNodeWithText("Tài khoản").assertExists()
        restoration.emulateSavedInstanceStateRestore()
        compose.onNodeWithText("Tài khoản").assertExists()
    }

    @Test
    fun revokedPermissionsCloseActivePrivateScreen() {
        val state =
            mutableStateOf(
                AppState(
                    status = AccessStatus.READY,
                    permissions = PermissionPolicy(listOf("resource.view", "booking.view")),
                )
            )
        compose.setContent {
            UmtSpaceTheme {
                UmtSpaceNavigation(
                    state.value,
                    {},
                    { androidx.compose.material3.Text("Phòng thử nghiệm") },
                    {},
                ) {}
            }
        }
        compose.onNodeWithTag("nav_rooms").performClick()
        compose.onNodeWithText("Phòng thử nghiệm").assertExists()
        compose.runOnIdle { state.value = AppState(status = AccessStatus.READY) }
        compose.onNodeWithTag("nav_rooms").assertDoesNotExist()
        compose.onNodeWithTag("nav_home").assertIsSelected()
        compose.onNodeWithText("Phòng thử nghiệm").assertDoesNotExist()
        val context = androidx.test.platform.app.InstrumentationRegistry.getInstrumentation()
            .targetContext
        compose.onNodeWithText(context.getString(R.string.ui_home_find)).assertDoesNotExist()
    }

    @Test
    fun operationsTabDependsOnPermissionEvenWithNoBookings() {
        val state = mutableStateOf(AppState(status = AccessStatus.READY,
            permissions = PermissionPolicy(listOf("booking.view", "booking.approve"))))
        compose.setContent {
            UmtSpaceTheme {
                UmtSpaceNavigation(state.value, {}, {}, {}, operationsContent = {
                    androidx.compose.material3.Text("Empty queue")
                }) {}
            }
        }
        compose.onNodeWithTag("nav_operations").assertDoesNotExist()
        compose.runOnIdle {
            state.value = state.value.copy(permissions = PermissionPolicy(listOf("booking.view", "booking.openRoom")))
        }
        compose.onNodeWithTag("nav_operations").performClick()
        compose.onNodeWithText("Empty queue").assertExists()
        compose.runOnIdle {
            state.value = state.value.copy(permissions = PermissionPolicy(listOf("booking.view")))
        }
        compose.onNodeWithTag("nav_operations").assertDoesNotExist()
        compose.onNodeWithText("Empty queue").assertDoesNotExist()
    }
}
