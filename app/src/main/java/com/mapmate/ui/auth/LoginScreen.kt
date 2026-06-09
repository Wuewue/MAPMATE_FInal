package com.mapmate.ui.auth

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Email
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.mapmate.ui.components.NavXTextField
import com.mapmate.ui.components.PrimaryButton
import com.mapmate.ui.map.StaticMapHero
import com.mapmate.ui.theme.DMSans
import com.mapmate.ui.theme.NavX
import com.mapmate.ui.theme.Syne

// onSubmit carries the typed email up to AuthFlow so real mode can call requestOtp(email).
// initialSignUp picks the starting mode (true = "Create account", false = "Sign in");
// the user can flip between the two with the toggle link at the bottom. Both modes use the
// SAME email→OTP flow (the doc is OTP-only, UC-A1/A2) — a brand-new email auto-creates the
// account on verify, so "create account" is a real, working path, just framed differently.
@Composable
fun LoginScreen(
    onSubmit: (String) -> Unit,
    initialSignUp: Boolean = false,
    isLoading: Boolean = false,
    errorMessage: String? = null,
) {

    var email by remember { mutableStateOf("") }
    var signUp by remember { mutableStateOf(initialSignUp) }

    // edge-to-edge: the hero map + scrim cover the top (incl. the status-bar zone) so
    // nothing bright bleeds behind the clock; the form below sits on the solid bg.
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(NavX.bg)
    ) {
        // hero — the real (light) map, fading into the form
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(230.dp)
        ) {
            StaticMapHero(modifier = Modifier.fillMaxSize())
            // dark scrim: near-solid dark at the top (status bar + map read as one dark zone),
            // map shows only as a faint texture, fully solid into the form colour by the bottom
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.verticalGradient(
                            0f to NavX.bg.copy(alpha = 0.94f),
                            0.45f to NavX.bg.copy(alpha = 0.60f),
                            1f to NavX.bg,
                        )
                    )
            )

            // logo bottom-left
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .padding(start = 24.dp, bottom = 20.dp)
            ) {
                Text(
                    text = "Map",
                    fontFamily = Syne,
                    fontWeight = FontWeight.ExtraBold,
                    fontSize = 32.sp,
                    color = NavX.text
                )
                Text(
                    text = "Mate",
                    fontFamily = Syne,
                    fontWeight = FontWeight.ExtraBold,
                    fontSize = 32.sp,
                    color = NavX.accentLight
                )
                Spacer(modifier = Modifier.width(8.dp))
                // small accent dot
                Box(
                    modifier = Modifier
                        .size(8.dp)
                        .background(
                            color = NavX.accent,
                            shape = androidx.compose.foundation.shape.CircleShape
                        )
                )
            }
        }

        // scrollable body
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 24.dp)
        ) {
            Spacer(modifier = Modifier.height(28.dp))

            Text(
                text = if (signUp) "Create your account" else "Welcome back",
                fontFamily = Syne,
                fontWeight = FontWeight.ExtraBold,
                fontSize = 27.sp,
                color = NavX.text
            )

            Spacer(modifier = Modifier.height(6.dp))

            Text(
                text = if (signUp)
                    "Enter your email — we'll send a code to verify it"
                else
                    "Sign in to keep sharing with your circle",
                fontFamily = DMSans,
                fontSize = 14.sp,
                color = NavX.muted
            )

            Spacer(modifier = Modifier.height(28.dp))

            NavXTextField(
                value = email,
                onValueChange = { email = it },
                label = "Email",
                placeholder = "you@example.com",
                leadingIcon = Icons.Rounded.Email,
                keyboardType = KeyboardType.Email
            )

            Spacer(modifier = Modifier.height(20.dp))

            if (errorMessage != null) {
                Text(
                    text = errorMessage,
                    fontFamily = DMSans,
                    fontSize = 13.sp,
                    color = NavX.danger
                )

                Spacer(modifier = Modifier.height(12.dp))
            }

            // email-only flow (UC-A1) — taps the CTA -> sends the otp, moves to the otp screen.
            // same action for both modes; a new email auto-creates the account on verify.
            PrimaryButton(
                text = if (isLoading) "Sending code..." else if (signUp) "Create Account" else "Sign In",
                onClick = { onSubmit(email) },
                modifier = Modifier.fillMaxWidth(),
                enabled = !isLoading
            )

            Spacer(modifier = Modifier.height(28.dp))

            // mode toggle row — flips between sign-in and create-account copy
            Row(
                horizontalArrangement = Arrangement.Center,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = if (signUp) "Already have an account? " else "New here? ",
                    fontFamily = DMSans,
                    fontSize = 13.sp,
                    color = NavX.muted
                )
                Text(
                    text = if (signUp) "Sign in" else "Create account",
                    fontFamily = DMSans,
                    fontSize = 13.sp,
                    color = NavX.accentLight,
                    modifier = Modifier.clickable { signUp = !signUp }
                )
            }

            Spacer(modifier = Modifier.height(24.dp))
        }
    }
}
