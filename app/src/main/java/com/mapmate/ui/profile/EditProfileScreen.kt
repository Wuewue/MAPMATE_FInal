package com.mapmate.ui.profile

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
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.AccountCircle
import androidx.compose.material.icons.rounded.Email
import androidx.compose.material.icons.rounded.Info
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
import com.mapmate.data.remote.MyProfile
import com.mapmate.ui.components.NavXTextField
import com.mapmate.ui.components.PrimaryButton
import com.mapmate.ui.components.RoundIconButton
import androidx.compose.foundation.layout.Row
import com.mapmate.ui.theme.NavX
import com.mapmate.ui.theme.Syne

// edit profile screen — prefilled from the real profile, saves via vm.updateMyProfile
@Composable
fun EditProfileScreen(
    myProfile: MyProfile?,
    onSave: (displayName: String, username: String, bio: String, phone: String) -> Unit,
    onBack: () -> Unit,
) {
    // prefill fields from whatever the profile currently holds
    var displayName by remember { mutableStateOf(myProfile?.displayName.orEmpty()) }
    var username by remember { mutableStateOf(myProfile?.username.orEmpty()) }
    var bio by remember { mutableStateOf(myProfile?.bio.orEmpty()) }
    var phone by remember { mutableStateOf(myProfile?.phone.orEmpty()) }

    Column(
        Modifier
            .fillMaxSize()
            .background(NavX.bg)
            .statusBarsPadding()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 18.dp)
            .padding(top = 8.dp, bottom = 40.dp),
    ) {
        // header row
        Row(verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
            RoundIconButton(icon = Icons.AutoMirrored.Rounded.ArrowBack, onClick = onBack)
            Text(
                "Edit Profile",
                fontFamily = Syne,
                fontWeight = FontWeight.ExtraBold,
                fontSize = 25.sp,
                color = NavX.text,
                modifier = Modifier.padding(start = 12.dp),
            )
        }

        Spacer(Modifier.height(22.dp))

        NavXTextField(
            value = displayName,
            onValueChange = { displayName = it },
            label = "Display name",
            placeholder = "Your name",
            leadingIcon = Icons.Rounded.AccountCircle,
        )

        Spacer(Modifier.height(14.dp))

        NavXTextField(
            value = username,
            onValueChange = { username = it },
            label = "Username",
            placeholder = "e.g. mike",
            leadingIcon = Icons.Rounded.Email,
        )

        Spacer(Modifier.height(14.dp))

        NavXTextField(
            value = bio,
            onValueChange = { bio = it },
            label = "Bio",
            placeholder = "A short bio (optional)",
            leadingIcon = Icons.Rounded.Info,
        )

        Spacer(Modifier.height(14.dp))

        NavXTextField(
            value = phone,
            onValueChange = { phone = it },
            label = "Phone",
            placeholder = "+1 555 000 0000",
            leadingIcon = Icons.Rounded.Phone,
        )

        Spacer(Modifier.height(28.dp))

        PrimaryButton(
            text = "Save",
            onClick = { onSave(displayName, username, bio, phone) },
            modifier = Modifier.fillMaxWidth(),
        )
    }
}
