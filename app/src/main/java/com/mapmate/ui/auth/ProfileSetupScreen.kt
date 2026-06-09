package com.mapmate.ui.auth

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AccountCircle
import androidx.compose.material.icons.rounded.Email
import androidx.compose.material.icons.rounded.Phone
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.mapmate.ui.components.NavXTextField
import com.mapmate.ui.components.PrimaryButton
import com.mapmate.ui.theme.DMSans
import com.mapmate.ui.theme.NavX
import com.mapmate.ui.theme.Syne

// shown to brand-new users (username is blank after OTP sign-in) before the main shell
// UR-A3: collect display name, username, phone before letting the user in
@Composable
fun ProfileSetupScreen(
    onSave: (displayName: String, username: String, phone: String) -> Unit,
) {
    var displayName by remember { mutableStateOf("") }
    var username by remember { mutableStateOf("") }
    var phone by remember { mutableStateOf("") }

    Column(
        Modifier
            .fillMaxSize()
            .background(NavX.bg)
            .statusBarsPadding()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 24.dp)
            .padding(top = 48.dp, bottom = 40.dp),
    ) {
        Text(
            "Set up your profile",
            fontFamily = Syne,
            fontWeight = FontWeight.ExtraBold,
            fontSize = 28.sp,
            color = NavX.text,
        )

        Spacer(Modifier.height(6.dp))

        Text(
            "Just a few things before you get started",
            fontFamily = DMSans,
            fontSize = 14.sp,
            color = NavX.muted,
        )

        Spacer(Modifier.height(32.dp))

        NavXTextField(
            value = displayName,
            onValueChange = { displayName = it },
            label = "Display name",
            placeholder = "What should friends call you?",
            leadingIcon = Icons.Rounded.AccountCircle,
        )

        Spacer(Modifier.height(14.dp))

        NavXTextField(
            value = username,
            onValueChange = { username = it },
            label = "Username",
            placeholder = "e.g. mike (letters, numbers, _ .)",
            leadingIcon = Icons.Rounded.Email,
        )

        Spacer(Modifier.height(14.dp))

        NavXTextField(
            value = phone,
            onValueChange = { phone = it },
            label = "Phone (optional)",
            placeholder = "+1 555 000 0000",
            leadingIcon = Icons.Rounded.Phone,
        )

        Spacer(Modifier.height(32.dp))

        // only enable Save when required fields are filled
        PrimaryButton(
            text = "Let's go",
            onClick = { onSave(displayName, username, phone) },
            modifier = Modifier.fillMaxWidth(),
            enabled = displayName.isNotBlank() && username.isNotBlank(),
        )
    }
}
