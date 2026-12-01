package az.adiak.teammaker.mobile.ui.onboarding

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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.text.KeyboardOptions
import az.adiak.teammaker.mobile.data.Classroom
import az.adiak.teammaker.mobile.i18n.I18n
import az.adiak.teammaker.mobile.ui.Screen
import az.adiak.teammaker.mobile.ui.components.AdiakCard
import az.adiak.teammaker.mobile.ui.components.EmptyBlock
import az.adiak.teammaker.mobile.ui.components.Pill
import az.adiak.teammaker.mobile.ui.components.PrimaryButton
import az.adiak.teammaker.mobile.ui.components.adiakTextFieldColors
import az.adiak.teammaker.mobile.ui.theme.Adiak

@Composable
fun SetPasswordScreen(
    screen: Screen.SetPassword,
    onSubmit: (String, String) -> Unit,
) {
    val colors = Adiak.colors
    var first by rememberSaveable { mutableStateOf("") }
    var second by rememberSaveable { mutableStateOf("") }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(Brush.linearGradient(colors.gradientCanvas))
            .verticalScroll(rememberScrollState())
            .imePadding()
            .padding(24.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Spacer(Modifier.height(24.dp))
        Text(
            text = I18n.t("Set a new password"),
            style = MaterialTheme.typography.displayMedium,
            color = colors.text,
        )
        Text(
            text = I18n.t("Your temporary password stops working after this."),
            style = MaterialTheme.typography.bodyMedium,
            color = colors.secondary,
        )
        Spacer(Modifier.height(8.dp))
        OutlinedTextField(
            value = first,
            onValueChange = { first = it },
            modifier = Modifier.fillMaxWidth(),
            singleLine = true,
            label = { Text(I18n.t("New password (min 6)")) },
            visualTransformation = PasswordVisualTransformation(),
            colors = adiakTextFieldColors(),
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
        )
        OutlinedTextField(
            value = second,
            onValueChange = { second = it },
            modifier = Modifier.fillMaxWidth(),
            singleLine = true,
            label = { Text(I18n.t("New password")) },
            visualTransformation = PasswordVisualTransformation(),
            colors = adiakTextFieldColors(),
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
        )
        if (screen.error != null) {
            Text(screen.error, color = colors.danger, style = MaterialTheme.typography.bodyMedium)
        }
        PrimaryButton(
            text = I18n.t("Save and continue"),
            onClick = { onSubmit(first, second) },
            loading = screen.busy,
        )
    }
}

@Composable
fun PickClassScreen(
    screen: Screen.PickClass,
    onPick: (String) -> Unit,
) {
    val colors = Adiak.colors
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(Brush.linearGradient(colors.gradientCanvas))
            .verticalScroll(rememberScrollState())
            .padding(24.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Spacer(Modifier.height(16.dp))
        Text(
            text = if (screen.staff) I18n.t("Choose a class") else I18n.t("Choose your class"),
            style = MaterialTheme.typography.displayMedium,
            color = colors.text,
        )
        Text(
            text = if (screen.staff) {
                I18n.t("Choose the class you want to open.")
            } else {
                I18n.t("Pick the class you study in. You can set it only once; an admin can change it later.")
            },
            style = MaterialTheme.typography.bodyMedium,
            color = colors.secondary,
        )
        Spacer(Modifier.height(4.dp))

        if (screen.options.isEmpty()) {
            EmptyBlock(
                title = I18n.t("Choose a class"),
                body = I18n.t("No classes have been created yet. Ask your class representative or an admin."),
            )
        }

        screen.options.forEach { option -> ClassRow(option, enabled = !screen.busy, onPick = onPick) }

        if (screen.error != null) {
            Text(screen.error, color = colors.danger, style = MaterialTheme.typography.bodyMedium)
        }
    }
}

@Composable
private fun ClassRow(option: Classroom, enabled: Boolean, onPick: (String) -> Unit) {
    val colors = Adiak.colors
    AdiakCard(
        onClick = { if (enabled) onPick(option.tag) },
        padding = 14.dp,
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Column(Modifier.padding(end = 8.dp)) {
                Text(
                    text = option.title.ifBlank { option.tag },
                    style = MaterialTheme.typography.titleMedium,
                    color = colors.text,
                )
                Text(
                    text = option.tag,
                    style = MaterialTheme.typography.bodyMedium,
                    color = colors.secondary,
                )
            }
            Pill(text = option.tag)
        }
    }
}
