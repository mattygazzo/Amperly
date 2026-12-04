package com.amperly.app.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.Visibility
import androidx.compose.material.icons.outlined.VisibilityOff
import androidx.compose.material3.Checkbox
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.amperly.app.data.LoginStep
import com.amperly.app.ui.ActionButton
import com.amperly.app.ui.C
import com.amperly.app.ui.Card
import com.amperly.app.ui.Hint
import com.amperly.app.ui.MainViewModel
import kotlinx.coroutines.launch
import java.util.Locale

@Composable
fun LoginScreen(vm: MainViewModel) {
    val scope = rememberCoroutineScope()
    var email by rememberSaveable { mutableStateOf(vm.prefillEmail) }
    var password by rememberSaveable { mutableStateOf("") }
    var country by rememberSaveable { mutableStateOf(Locale.getDefault().country.ifBlank { "IT" }) }
    var remember by rememberSaveable { mutableStateOf(true) }
    var showPw by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var codeTarget by rememberSaveable { mutableStateOf<String?>(null) }
    var code by rememberSaveable { mutableStateOf("") }

    fun onResult(r: Result<LoginStep>) {
        busy = false
        r.onSuccess { if (it is LoginStep.NeedCode) { codeTarget = it.to; error = null } }
        r.onFailure { error = it.message ?: "Login failed" }
    }

    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).imePadding().padding(24.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Spacer(Modifier.height(32.dp))
        Text("Amperly", fontSize = 34.sp, fontWeight = FontWeight.Bold, color = C.text)
        Text("Your Renault EV, without the clutter.", fontSize = 16.sp, color = C.sub)
        Spacer(Modifier.height(8.dp))

        vm.loginNotice?.let { Text(it, color = C.amber, fontSize = 14.sp) }

        if (codeTarget == null) {
            OutlinedTextField(
                email, { email = it }, Modifier.fillMaxWidth(), label = { Text("MY Renault e-mail") }, singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email, imeAction = ImeAction.Next),
            )
            OutlinedTextField(
                password, { password = it }, Modifier.fillMaxWidth(), label = { Text("Password") }, singleLine = true,
                visualTransformation = if (showPw) VisualTransformation.None else PasswordVisualTransformation(),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password, imeAction = ImeAction.Done),
                trailingIcon = {
                    IconButton({ showPw = !showPw }) { Icon(if (showPw) Icons.Outlined.VisibilityOff else Icons.Outlined.Visibility, null) }
                },
            )
            OutlinedTextField(
                country, { country = it.take(2).uppercase() }, Modifier.width(140.dp), label = { Text("Country") }, singleLine = true,
            )
            Row(verticalAlignment = Alignment.CenterVertically) {
                Checkbox(remember, { remember = it })
                Text("Stay signed in (store the password encrypted on this phone)", color = C.sub, fontSize = 14.sp)
            }
            error?.let { Text(it, color = C.red, fontSize = 14.sp) }
            ActionButton(
                "Sign in", busy = busy, enabled = email.isNotBlank() && password.isNotBlank(),
                modifier = Modifier.fillMaxWidth(),
            ) {
                busy = true; error = null
                scope.launch { onResult(vm.login(email, password, country, remember)) }
            }
            TextButton(onClick = { vm.demo() }, Modifier.align(Alignment.CenterHorizontally)) {
                Text("Try the demo (no account needed)", color = C.sub)
            }
        } else {
            Text("Verification code", fontSize = 20.sp, fontWeight = FontWeight.SemiBold, color = C.text)
            Hint("Renault sent a one-time code to $codeTarget. This phone will be remembered, so you won't need a code every time.")
            OutlinedTextField(
                code, { code = it.filter(Char::isLetterOrDigit).take(8) }, Modifier.fillMaxWidth(), label = { Text("Code") }, singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number, imeAction = ImeAction.Done),
            )
            error?.let { Text(it, color = C.red, fontSize = 14.sp) }
            ActionButton("Verify", busy = busy, enabled = code.length >= 4, modifier = Modifier.fillMaxWidth()) {
                busy = true; error = null
                scope.launch { onResult(vm.submitCode(code)) }
            }
            TextButton(onClick = { codeTarget = null; code = ""; error = null }) { Text("Back", color = C.sub) }
        }

        Hint("Unofficial app, not affiliated with or endorsed by Renault. Use at your own risk.")
        Spacer(Modifier.height(8.dp))
        Card {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Outlined.Lock, null, Modifier.size(18.dp), tint = C.green)
                Spacer(Modifier.width(8.dp))
                Text("Your credentials stay between you and Renault", fontWeight = FontWeight.SemiBold, color = C.text, fontSize = 14.sp)
            }
            Hint(
                "Amperly has no server of its own. Your e-mail and password are sent only to Renault's login service " +
                    "(accounts.eu1.gigya.com) and car data comes only from Renault's API (api-wired-prod-1-euw1.wrd-aws.com). " +
                    "Requests to any other address are blocked in code. No analytics, no ads, no crash reporting. " +
                    "Tokens and settings are stored encrypted with the Android Keystore and excluded from backups."
            )
        }
    }
}
