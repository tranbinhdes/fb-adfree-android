package com.fb.adfree.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.Shield
import androidx.compose.material.icons.outlined.Visibility
import androidx.compose.material.icons.outlined.VisibilityOff
import androidx.compose.material.icons.outlined.WarningAmber
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.fb.adfree.R
import com.fb.adfree.domain.SavedAccount
import com.fb.adfree.ui.LoginUiState
import com.fb.adfree.ui.theme.FbColors
import com.fb.adfree.ui.theme.FbSpacing

@Composable
fun LoginScreen(
    loginState: LoginUiState,
    isCheckpointTripped: Boolean = false,
    checkpointMessage: String? = null,
    savedAccounts: List<SavedAccount> = emptyList(),
    isAddingAccount: Boolean = false,
    onSwitchToSavedAccount: (String) -> Unit = {},
    onRemoveSavedAccount: (String) -> Unit = {},
    onCancelAddAccount: () -> Unit = {},
    onLoginClick: (email: String, password: String) -> Unit,
    onSubmitTwoFactor: (code: String) -> Unit,
    onCancelTwoFactor: () -> Unit,
    onLoginWithCookieFields: (cUser: String, xs: String, datr: String, fr: String, rawCookieOrToken: String) -> Unit,
    onResetCheckpointAndLogout: () -> Unit = {},
    onDirectWebLoginClick: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    @Suppress("DEPRECATION")
    val clipboardManager = LocalClipboardManager.current
    var cUserInput by rememberSaveable { mutableStateOf("") }
    var xsInput by rememberSaveable { mutableStateOf("") }
    var datrInput by rememberSaveable { mutableStateOf("") }
    var frInput by rememberSaveable { mutableStateOf("") }
    var rawCookieInput by rememberSaveable { mutableStateOf("") }

    var showPasswordLogin by rememberSaveable { mutableStateOf(false) }
    var email by rememberSaveable { mutableStateOf("") }
    var password by rememberSaveable { mutableStateOf("") }
    var passwordVisible by rememberSaveable { mutableStateOf(false) }
    var twoFactorCode by rememberSaveable { mutableStateOf("") }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(FbColors.Canvas)
            .verticalScroll(rememberScrollState())
            .padding(horizontal = FbSpacing.Xl, vertical = FbSpacing.Xxl)
            .testTag("login_screen"),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        if (isAddingAccount) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = FbSpacing.Sm),
                verticalAlignment = Alignment.CenterVertically
            ) {
                TextButton(
                    onClick = onCancelAddAccount,
                    modifier = Modifier.testTag("login_cancel_add_account")
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                        contentDescription = "Back",
                        tint = FbColors.Blue,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(FbSpacing.Xxs))
                    Text("Quay lại tài khoản đang dùng", color = FbColors.Blue)
                }
            }
        }

        Spacer(modifier = Modifier.height(FbSpacing.Sm))

        Image(
            painter = painterResource(id = R.drawable.ic_brand_logo),
            contentDescription = "FB AdFree Logo",
            modifier = Modifier.size(68.dp)
        )
        Spacer(modifier = Modifier.height(FbSpacing.Xs))

        Text(
            text = "facebook",
            color = FbColors.Blue,
            fontSize = 34.sp,
            fontWeight = FontWeight.Bold,
            letterSpacing = (-1).sp,
            modifier = Modifier.testTag("login_wordmark")
        )
        Spacer(modifier = Modifier.height(FbSpacing.Xxs))
        Text(
            text = if (isAddingAccount) "Thêm tài khoản mới vào thiết bị" else "Không quảng cáo · Chuyển nhanh đa tài khoản",
            style = MaterialTheme.typography.bodySmall,
            color = FbColors.TextSecondary
        )

        Spacer(modifier = Modifier.height(FbSpacing.Lg))

        if (savedAccounts.isNotEmpty()) {
            Surface(
                color = FbColors.Surface,
                shape = RoundedCornerShape(12.dp),
                border = BorderStroke(1.dp, FbColors.Divider),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = FbSpacing.Sm)
                    .testTag("login_saved_accounts_card")
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(FbSpacing.Md),
                    verticalArrangement = Arrangement.spacedBy(FbSpacing.Xs)
                ) {
                    Text(
                        text = "Tài khoản đã lưu (Chạm để chuyển nhanh)",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold
                    )
                    savedAccounts.forEach { acc ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(8.dp))
                                .background(FbColors.Canvas)
                                .clickable { onSwitchToSavedAccount(acc.accountKey) }
                                .padding(horizontal = FbSpacing.Sm, vertical = FbSpacing.Xs)
                                .testTag("saved_account_${acc.accountKey}"),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(FbSpacing.Sm),
                                modifier = Modifier.weight(1f)
                            ) {
                                Surface(
                                    color = Color(acc.avatarColorHex),
                                    shape = CircleShape,
                                    modifier = Modifier.size(36.dp)
                                ) {
                                    Column(
                                        horizontalAlignment = Alignment.CenterHorizontally,
                                        verticalArrangement = Arrangement.Center
                                    ) {
                                        Text(
                                            text = acc.avatarInitials,
                                            color = Color.White,
                                            fontWeight = FontWeight.Bold,
                                            fontSize = 13.sp
                                        )
                                    }
                                }
                                Column {
                                    Text(
                                        text = acc.displayName,
                                        style = MaterialTheme.typography.bodyMedium,
                                        fontWeight = FontWeight.SemiBold,
                                        color = FbColors.TextPrimary
                                    )
                                    Text(
                                        text = "ID: ${acc.userId}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = FbColors.TextSecondary
                                    )
                                }
                            }
                            IconButton(
                                onClick = { onRemoveSavedAccount(acc.accountKey) },
                                modifier = Modifier
                                    .size(28.dp)
                                    .testTag("remove_saved_${acc.accountKey}")
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.Close,
                                    contentDescription = "Remove account",
                                    tint = FbColors.TextSecondary,
                                    modifier = Modifier.size(16.dp)
                                )
                            }
                        }
                    }
                }
            }
        }

        // Primary Option: Direct Official Facebook Web Login (Email/Phone + Password + 2FA)
        Surface(
            color = FbColors.Surface,
            shape = RoundedCornerShape(12.dp),
            border = BorderStroke(1.5.dp, FbColors.Blue),
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = FbSpacing.Sm)
                .testTag("login_direct_meta_card")
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(FbSpacing.Md),
                verticalArrangement = Arrangement.spacedBy(FbSpacing.Xs)
            ) {
                Text(
                    text = "Đăng nhập Facebook chính thức (Khuyên dùng)",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = FbColors.Blue
                )
                Text(
                    text = "Nhập Email / SĐT + Mật khẩu + 2FA trực tiếp trên nhân Facebook thật của Meta, không quảng cáo và tự động lưu vào kho chuyển đổi nhiều tài khoản.",
                    style = MaterialTheme.typography.bodySmall,
                    color = FbColors.TextSecondary
                )
                Button(
                    onClick = onDirectWebLoginClick,
                    enabled = !loginState.isLoading,
                    colors = ButtonDefaults.buttonColors(containerColor = FbColors.Blue, contentColor = Color.White),
                    shape = RoundedCornerShape(8.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .testTag("login_direct_meta_btn")
                ) {
                    Text(
                        text = "Đăng nhập trực tiếp trên Facebook",
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }

        if (isCheckpointTripped) {
            Surface(
                color = FbColors.ErrorRed.copy(alpha = 0.08f),
                border = BorderStroke(1.dp, FbColors.ErrorRed.copy(alpha = 0.4f)),
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = FbSpacing.Sm)
                    .testTag("checkpoint_breaker_banner")
            ) {
                Column(
                    modifier = Modifier.padding(FbSpacing.Md),
                    verticalArrangement = Arrangement.spacedBy(FbSpacing.Xs)
                ) {
                    Text(
                        text = "Checkpoint protection active",
                        style = MaterialTheme.typography.titleSmall,
                        color = FbColors.ErrorRed
                    )
                    Text(
                        text = checkpointMessage
                            ?: "Background Meta requests are paused to protect your account from checkpoint locks.",
                        style = MaterialTheme.typography.bodySmall,
                        color = FbColors.TextPrimary
                    )
                    OutlinedButton(
                        onClick = onResetCheckpointAndLogout,
                        border = BorderStroke(1.dp, FbColors.ErrorRed),
                        shape = RoundedCornerShape(8.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("checkpoint_reset_btn")
                    ) {
                        Text("Reset & Log out", color = FbColors.ErrorRed)
                    }
                }
            }
        }

        Surface(
            color = FbColors.Surface,
            shape = RoundedCornerShape(12.dp),
            border = BorderStroke(1.dp, FbColors.Divider),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(FbSpacing.Md),
                verticalArrangement = Arrangement.spacedBy(FbSpacing.Sm)
            ) {
                if (!loginState.errorMessage.isNullOrBlank()) {
                    Surface(
                        color = FbColors.ErrorRed.copy(alpha = 0.08f),
                        border = BorderStroke(1.dp, FbColors.ErrorRed.copy(alpha = 0.35f)),
                        shape = RoundedCornerShape(8.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("login_error_banner")
                    ) {
                        Text(
                            text = loginState.errorMessage,
                            style = MaterialTheme.typography.bodySmall,
                            color = FbColors.ErrorRed,
                            modifier = Modifier.padding(FbSpacing.Sm)
                        )
                    }
                }

                if (loginState.pendingTwoFactorFirstFactor != null) {
                    Text(
                        text = "Two-factor authentication",
                        style = MaterialTheme.typography.titleMedium
                    )
                    Text(
                        text = loginState.twoFactorPrompt ?: "Enter the 6-digit login code from your authenticator app",
                        style = MaterialTheme.typography.bodySmall,
                        color = FbColors.TextSecondary
                    )
                    OutlinedTextField(
                        value = twoFactorCode,
                        onValueChange = { twoFactorCode = it },
                        label = { Text("Login code") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        shape = RoundedCornerShape(8.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("login_2fa_code")
                    )
                    Button(
                        onClick = { onSubmitTwoFactor(twoFactorCode) },
                        enabled = !loginState.isLoading,
                        colors = ButtonDefaults.buttonColors(containerColor = FbColors.Blue, contentColor = Color.White),
                        shape = RoundedCornerShape(8.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .testTag("login_2fa_submit")
                    ) {
                        if (loginState.isLoading) {
                            CircularProgressIndicator(
                                color = Color.White,
                                strokeWidth = 2.dp,
                                modifier = Modifier.size(20.dp)
                            )
                        } else {
                            Text("Verify code", fontWeight = FontWeight.SemiBold)
                        }
                    }
                    TextButton(
                        onClick = onCancelTwoFactor,
                        modifier = Modifier
                            .align(Alignment.CenterHorizontally)
                            .testTag("login_2fa_cancel")
                    ) {
                        Text("Back to login options", color = FbColors.TextSecondary)
                    }
                } else {
                    // Primary Recommended Anti-Checkpoint Mode: Safe Session Cookie Import
                    Column(
                        verticalArrangement = Arrangement.spacedBy(FbSpacing.Xs),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("login_cookie_tab")
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(FbSpacing.Xs)
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Shield,
                                contentDescription = null,
                                tint = FbColors.OnlineGreen,
                                modifier = Modifier.size(18.dp)
                            )
                            Text(
                                text = "Safe Session Cookie Login",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = "Recommended to avoid Meta checkpoints. Paste browser session cookies or an OAuth token.",
                                style = MaterialTheme.typography.bodySmall,
                                color = FbColors.TextSecondary,
                                modifier = Modifier.weight(1f)
                            )
                            TextButton(
                                onClick = {
                                    val clip = clipboardManager.getText()?.text?.trim().orEmpty()
                                    if (clip.isNotEmpty()) {
                                        if (clip.contains("c_user=", ignoreCase = true) || clip.contains("xs=", ignoreCase = true)) {
                                            rawCookieInput = clip
                                            clip.replace('\n', ';').split(';').forEach { part ->
                                                val eq = part.indexOf('=')
                                                if (eq > 0) {
                                                    val k = part.substring(0, eq).trim().lowercase()
                                                    val v = part.substring(eq + 1).trim().trim('"', '\'')
                                                    when (k) {
                                                        "c_user" -> cUserInput = v
                                                        "xs" -> xsInput = v
                                                        "datr" -> datrInput = v
                                                        "fr" -> frInput = v
                                                    }
                                                }
                                            }
                                        } else {
                                            rawCookieInput = clip
                                        }
                                    }
                                },
                                modifier = Modifier.testTag("login_paste_clipboard_btn")
                            ) {
                                Text("Dán nhanh", color = FbColors.Blue, fontWeight = FontWeight.SemiBold)
                            }
                        }

                        OutlinedTextField(
                            value = cUserInput,
                            onValueChange = { cUserInput = it },
                            label = { Text("c_user (ví dụ: 100088431777721)") },
                            singleLine = true,
                            shape = RoundedCornerShape(8.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("login_cookie_c_user")
                        )
                        if (cUserInput.trim().startsWith("0")) {
                            Text(
                                text = "Lưu ý: Mã c_user chuẩn của Facebook không bắt đầu bằng số 0 (thường là 1000... hoặc 615...). Hãy kiểm tra xem bạn có copy thiếu chữ số đầu tiên (số 1) không nhé!",
                                style = MaterialTheme.typography.labelSmall,
                                color = FbColors.ErrorRed
                            )
                        }

                        OutlinedTextField(
                            value = xsInput,
                            onValueChange = { xsInput = it },
                            label = { Text("xs (copy toàn bộ chuỗi cột Value)") },
                            minLines = 1,
                            maxLines = 2,
                            shape = RoundedCornerShape(8.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("login_cookie_xs")
                        )

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(FbSpacing.Xs)
                        ) {
                            OutlinedTextField(
                                value = datrInput,
                                onValueChange = { datrInput = it },
                                label = { Text("datr (optional)") },
                                singleLine = true,
                                shape = RoundedCornerShape(8.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("login_cookie_datr")
                            )
                            OutlinedTextField(
                                value = frInput,
                                onValueChange = { frInput = it },
                                label = { Text("fr (optional)") },
                                singleLine = true,
                                shape = RoundedCornerShape(8.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("login_cookie_fr")
                            )
                        }

                        OutlinedTextField(
                            value = rawCookieInput,
                            onValueChange = { rawCookieInput = it },
                            label = { Text("Or paste raw cookie string / OAuth token") },
                            minLines = 2,
                            maxLines = 3,
                            shape = RoundedCornerShape(8.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("login_cookie_input")
                        )

                        Button(
                            onClick = {
                                onLoginWithCookieFields(
                                    cUserInput,
                                    xsInput,
                                    datrInput,
                                    frInput,
                                    rawCookieInput
                                )
                            },
                            enabled = !loginState.isLoading,
                            colors = ButtonDefaults.buttonColors(containerColor = FbColors.Blue, contentColor = Color.White),
                            shape = RoundedCornerShape(8.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp)
                                .testTag("login_cookie_submit")
                        ) {
                            if (loginState.isLoading) {
                                CircularProgressIndicator(
                                    color = Color.White,
                                    strokeWidth = 2.dp,
                                    modifier = Modifier.size(20.dp)
                                )
                            } else {
                                Text("Log in with Session Cookie", fontWeight = FontWeight.SemiBold)
                            }
                        }
                    }

                    HorizontalDivider(color = FbColors.Divider)

                    // Secondary Expandable Password Login (Higher Checkpoint Risk)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { showPasswordLogin = !showPasswordLogin }
                            .padding(vertical = FbSpacing.Xxs)
                            .testTag("login_password_section_toggle"),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(FbSpacing.Xs)
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Lock,
                                contentDescription = null,
                                tint = FbColors.TextSecondary,
                                modifier = Modifier.size(16.dp)
                            )
                            Text(
                                text = "Password Login (Higher Checkpoint Risk)",
                                style = MaterialTheme.typography.titleSmall,
                                color = FbColors.TextSecondary
                            )
                        }
                        Icon(
                            imageVector = if (showPasswordLogin) Icons.Filled.ExpandLess else Icons.Filled.ExpandMore,
                            contentDescription = null,
                            tint = FbColors.TextSecondary
                        )
                    }

                    if (showPasswordLogin) {
                        Column(verticalArrangement = Arrangement.spacedBy(FbSpacing.Xs)) {
                            Surface(
                                color = FbColors.ReactionWarm.copy(alpha = 0.14f),
                                border = BorderStroke(1.dp, FbColors.ReactionAngry.copy(alpha = 0.4f)),
                                shape = RoundedCornerShape(8.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("login_password_risk_banner")
                            ) {
                                Row(
                                    modifier = Modifier.padding(FbSpacing.Sm),
                                    horizontalArrangement = Arrangement.spacedBy(FbSpacing.Xs),
                                    verticalAlignment = Alignment.Top
                                ) {
                                    Icon(
                                        imageVector = Icons.Outlined.WarningAmber,
                                        contentDescription = null,
                                        tint = FbColors.ReactionAngry,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Text(
                                        text = "Raw password login carries higher Meta checkpoint risk. No automatic retries are performed if Meta requests verification.",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = FbColors.TextPrimary
                                    )
                                }
                            }

                            OutlinedTextField(
                                value = email,
                                onValueChange = { email = it },
                                label = { Text("Email or mobile number") },
                                singleLine = true,
                                shape = RoundedCornerShape(8.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("login_email")
                            )

                            OutlinedTextField(
                                value = password,
                                onValueChange = { password = it },
                                label = { Text("Password") },
                                singleLine = true,
                                visualTransformation = if (passwordVisible) {
                                    VisualTransformation.None
                                } else {
                                    PasswordVisualTransformation()
                                },
                                trailingIcon = {
                                    IconButton(onClick = { passwordVisible = !passwordVisible }) {
                                        Icon(
                                            imageVector = if (passwordVisible) {
                                                Icons.Outlined.VisibilityOff
                                            } else {
                                                Icons.Outlined.Visibility
                                            },
                                            contentDescription = if (passwordVisible) "Hide password" else "Show password"
                                        )
                                    }
                                },
                                shape = RoundedCornerShape(8.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("login_password")
                            )

                            OutlinedButton(
                                onClick = { onLoginClick(email, password) },
                                enabled = !loginState.isLoading,
                                shape = RoundedCornerShape(8.dp),
                                border = BorderStroke(1.dp, FbColors.Blue),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(48.dp)
                                    .testTag("login_submit")
                            ) {
                                Text("Log in", color = FbColors.Blue, fontWeight = FontWeight.SemiBold)
                            }
                        }
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(FbSpacing.Md))
        Text(
            text = "© Bản quyền thuộc về Trần Bình (FB: Hira Takahashi)",
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.Medium,
            color = FbColors.TextSecondary
        )
        Text(
            text = "Ứng dụng độc lập, không liên kết với Meta Platforms, Inc.",
            style = MaterialTheme.typography.labelSmall,
            color = FbColors.TextMuted
        )
    }
}
