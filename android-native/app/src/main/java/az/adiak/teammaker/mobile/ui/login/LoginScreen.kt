package az.adiak.teammaker.mobile.ui.login

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import az.adiak.teammaker.mobile.i18n.I18n
import az.adiak.teammaker.mobile.i18n.Lang
import az.adiak.teammaker.mobile.ui.Screen
import az.adiak.teammaker.mobile.ui.components.PrimaryButton
import az.adiak.teammaker.mobile.ui.components.adiakTextFieldColors
import az.adiak.teammaker.mobile.ui.theme.Adiak

@Composable
fun LoginScreen(
    screen: Screen.Login,
    lang: Lang,
    onLang: (Lang) -> Unit,
    onLogin: (String, String) -> Unit,
) {
    val colors = Adiak.colors
    var rawId by rememberSaveable { mutableStateOf(screen.lastId) }
    var password by rememberSaveable { mutableStateOf("") }
    // A stale error must disappear as soon as the student starts fixing the input.
    var edited by rememberSaveable { mutableStateOf(false) }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Brush.linearGradient(colors.gradientCanvas)),
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .imePadding()
                .padding(horizontal = 24.dp, vertical = 32.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Spacer(Modifier.height(24.dp))
            Box(
                modifier = Modifier
                    .size(72.dp)
                    .background(Brush.linearGradient(colors.gradientBrand), CircleShape),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = "A",
                    color = colors.onPrimary,
                    fontSize = 34.sp,
                    fontWeight = FontWeight.ExtraBold,
                )
            }
            Spacer(Modifier.height(16.dp))
            Text(
                text = "ADIAK",
                style = MaterialTheme.typography.displayLarge,
                color = colors.text,
            )
            Text(
                text = I18n.t("Build your presentation team"),
                style = MaterialTheme.typography.bodyMedium,
                color = colors.secondary,
                textAlign = TextAlign.Center,
            )
            Spacer(Modifier.height(28.dp))

            Surface(
                modifier = Modifier.widthIn(max = 460.dp).fillMaxWidth(),
                shape = MaterialTheme.shapes.medium,
                color = colors.surface,
                shadowElevation = 4.dp,
            ) {
                Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    OutlinedTextField(
                        value = rawId,
                        onValueChange = { rawId = it; edited = true },
                        modifier = Modifier.fillMaxWidth(),
                        singleLine = true,
                        label = { Text(I18n.t("Your ID (for example ali.m)")) },
                        colors = adiakTextFieldColors(),
                        keyboardOptions = KeyboardOptions(
                            keyboardType = KeyboardType.Text,
                            imeAction = ImeAction.Next,
                        ),
                    )
                    OutlinedTextField(
                        value = password,
                        onValueChange = { password = it; edited = true },
                        modifier = Modifier.fillMaxWidth(),
                        singleLine = true,
                        label = { Text(I18n.t("Password")) },
                        visualTransformation = PasswordVisualTransformation(),
                        colors = adiakTextFieldColors(),
                        keyboardOptions = KeyboardOptions(
                            keyboardType = KeyboardType.Password,
                            imeAction = ImeAction.Done,
                        ),
                        keyboardActions = KeyboardActions(onDone = { edited = false; onLogin(rawId, password) }),
                    )

                    if (screen.error != null && !edited) {
                        Text(
                            text = screen.error,
                            color = colors.danger,
                            style = MaterialTheme.typography.bodyMedium,
                        )
                    }

                    PrimaryButton(
                        text = I18n.t("Log in"),
                        onClick = { edited = false; onLogin(rawId, password) },
                        loading = screen.busy,
                    )
                }
            }

            Spacer(Modifier.height(20.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                listOf(Lang.Az to "AZ", Lang.En to "EN").forEach { (code, label) ->
                    TextButton(onClick = { onLang(code) }) {
                        Text(
                            text = label,
                            color = if (lang == code) colors.primaryText else colors.secondary,
                            fontWeight = if (lang == code) FontWeight.Bold else FontWeight.Normal,
                        )
                    }
                }
            }
            Spacer(Modifier.height(8.dp))
        }
    }
}
