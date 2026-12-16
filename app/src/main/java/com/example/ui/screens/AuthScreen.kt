package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AccountCircle
import androidx.compose.material.icons.rounded.Email
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.GppGood
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.credentials.CredentialManager
import com.example.auth.onGoogleSignInClicked
import com.example.model.APP_BRAND_NAME
import com.example.model.APP_VERSION_LABEL
import com.example.ui.theme.AmberWarning
import com.example.ui.theme.DarkBlueCard
import com.example.ui.theme.DarkBlueSurface
import com.example.ui.theme.DeepNavy
import com.example.ui.theme.ElectricBlue
import com.example.ui.theme.EmeraldSuccess
import com.example.ui.theme.ErrorCrimson
import com.example.ui.theme.NeonCyan
import com.example.ui.theme.OutlineCyanGlow
import com.example.ui.theme.SoftBlueText

@Composable
fun AuthScreen(
    onAuthSuccess: () -> Unit = {},
    isAutoSigningIn: Boolean = false,
    onGoogleSignInOverride: (((() -> Unit), () -> Unit, (String) -> Unit) -> Unit)? = null
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val credentialManager = remember(context) { CredentialManager.create(context) }

    var isSigningIn by remember { mutableStateOf(false) }
    var authError by remember { mutableStateOf<String?>(null) }
    var showPrivacyDialog by remember { mutableStateOf(false) }
    var showTermsDialog by remember { mutableStateOf(false) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(Brush.verticalGradient(listOf(DeepNavy, DarkBlueSurface, DeepNavy)))
            .statusBarsPadding()
            .navigationBarsPadding()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp, vertical = 20.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        Spacer(Modifier.height(12.dp))

        // Text-Only Brand Identity (Strictly Zero Logo Images)
        Surface(
            color = DarkBlueCard,
            shape = RoundedCornerShape(22.dp),
            border = BorderStroke(1.2.dp, NeonCyan.copy(alpha = 0.7f)),
            modifier = Modifier
                .widthIn(max = 560.dp)
                .fillMaxWidth()
        ) {
            Column(
                modifier = Modifier.padding(22.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Surface(
                    color = ElectricBlue.copy(alpha = 0.22f),
                    shape = RoundedCornerShape(8.dp),
                    border = BorderStroke(1.dp, NeonCyan.copy(alpha = 0.55f))
                ) {
                    Text(
                        text = "$APP_BRAND_NAME • $APP_VERSION_LABEL",
                        style = MaterialTheme.typography.labelSmall,
                        color = SoftBlueText,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                    )
                }

                Text(
                    text = APP_BRAND_NAME,
                    style = MaterialTheme.typography.displaySmall,
                    color = NeonCyan,
                    fontWeight = FontWeight.ExtraBold,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.testTag("auth_brand_header")
                )

                Text(
                    text = "AI ရုပ်ရှင်စကားပြော ဘာသာပြန်နှင့် မြန်မာ Voiceover Studio",
                    style = MaterialTheme.typography.titleMedium,
                    color = Color.White,
                    fontWeight = FontWeight.Bold,
                    textAlign = TextAlign.Center
                )

                Text(
                    text = "အသုံးပြုသူတစ်ဦးချင်းစီ၏ ကိုယ်ပိုင် API Key များနှင့် Video Project များကို မိမိအကောင့်ဖြင့် သီးသန့်လုံခြုံစွာ ခွဲခြားအသုံးပြုရန် ဝင်ရောက်ပါ။",
                    style = MaterialTheme.typography.bodyMedium,
                    color = SoftBlueText,
                    textAlign = TextAlign.Center
                )
            }
        }

        // Primary Google Sign-In Card
        Card(
            colors = CardDefaults.cardColors(containerColor = DarkBlueSurface),
            shape = RoundedCornerShape(20.dp),
            border = BorderStroke(1.dp, OutlineCyanGlow),
            modifier = Modifier
                .widthIn(max = 560.dp)
                .fillMaxWidth()
        ) {
            Column(
                modifier = Modifier.padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(Icons.Rounded.AccountCircle, contentDescription = null, tint = NeonCyan)
                    Text(
                        text = "အကောင့်ဝင်ရောက်ရန်",
                        style = MaterialTheme.typography.titleMedium,
                        color = Color.White,
                        fontWeight = FontWeight.Bold
                    )
                }

                if (!authError.isNullOrBlank()) {
                    Surface(
                        color = ErrorCrimson.copy(alpha = 0.16f),
                        shape = RoundedCornerShape(12.dp),
                        border = BorderStroke(1.dp, ErrorCrimson.copy(alpha = 0.7f)),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("auth_error_banner")
                    ) {
                        Row(
                            modifier = Modifier.padding(12.dp),
                            verticalAlignment = Alignment.Top,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.ErrorOutline,
                                contentDescription = null,
                                tint = ErrorCrimson,
                                modifier = Modifier.size(18.dp)
                            )
                            Text(
                                text = authError!!,
                                style = MaterialTheme.typography.bodySmall,
                                color = Color.White
                            )
                        }
                    }
                }

                val loading = isSigningIn || isAutoSigningIn
                Button(
                    onClick = {
                        authError = null
                        isSigningIn = true
                        val onSuccess = {
                            isSigningIn = false
                            onAuthSuccess()
                        }
                        val onCancel = {
                            isSigningIn = false
                            authError = "Google Account ရွေးချယ်မှုကို ပယ်ဖျက်လိုက်ပါသည်။ ထပ်မံဝင်ရောက်နိုင်ပါသည်။"
                        }
                        val onFailure: (String) -> Unit = { msg ->
                            isSigningIn = false
                            authError = msg
                        }

                        if (onGoogleSignInOverride != null) {
                            onGoogleSignInOverride.invoke(onSuccess, onCancel, onFailure)
                        } else {
                            onGoogleSignInClicked(
                                context = context,
                                credentialManager = credentialManager,
                                scope = scope,
                                onAuthSuccess = onSuccess,
                                onAuthCancelled = onCancel,
                                onAuthError = onFailure
                            )
                        }
                    },
                    enabled = !loading,
                    shape = RoundedCornerShape(14.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = ElectricBlue,
                        contentColor = Color.White
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(52.dp)
                        .testTag("google_sign_in_button")
                ) {
                    if (loading) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(20.dp),
                            color = Color.White,
                            strokeWidth = 2.dp
                        )
                        Spacer(Modifier.width(10.dp))
                        Text("Google Account စစ်ဆေးနေသည်...", fontWeight = FontWeight.Bold)
                    } else {
                        Icon(Icons.Rounded.GppGood, contentDescription = null)
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = "Google ဖြင့် ဝင်မည်",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(Icons.Rounded.Lock, contentDescription = null, tint = EmeraldSuccess, modifier = Modifier.size(16.dp))
                    Text(
                        text = "ပထမဆုံးအကြိမ် ဝင်ရောက်သူများအတွက် User Profile ကို အလိုအလျောက် ဖန်တီးပေးပါမည်။",
                        style = MaterialTheme.typography.labelSmall,
                        color = SoftBlueText
                    )
                }

                HorizontalDivider(color = OutlineCyanGlow.copy(alpha = 0.5f))

                // Transparent status regarding Email/Password Firebase Console provisioning requirement
                Surface(
                    color = DarkBlueCard,
                    shape = RoundedCornerShape(12.dp),
                    border = BorderStroke(1.dp, AmberWarning.copy(alpha = 0.5f)),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("email_auth_notice_card")
                ) {
                    Row(
                        modifier = Modifier.padding(12.dp),
                        verticalAlignment = Alignment.Top,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Email,
                            contentDescription = null,
                            tint = AmberWarning,
                            modifier = Modifier.size(18.dp)
                        )
                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text(
                                text = "Email & Password Login အကြောင်း",
                                style = MaterialTheme.typography.labelMedium,
                                color = Color.White,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = "ဤ Build တွင် Google Sign-In ကို Firebase ဖြင့် အလိုအလျောက် ချိတ်ဆက်ပြီးဖြစ်ပါသည်။ Email/Password Sign-In ကိုမူ Firebase Console တွင် Email/Password Provider ကို ကိုယ်တိုင်ဖွင့်ပြီးမှသာ အသုံးပြုနိုင်ပါမည်။",
                                style = MaterialTheme.typography.labelSmall,
                                color = SoftBlueText
                            )
                        }
                    }
                }
            }
        }

        // Security & Privacy + Legal Links
        Card(
            colors = CardDefaults.cardColors(containerColor = DarkBlueSurface),
            shape = RoundedCornerShape(16.dp),
            border = BorderStroke(1.dp, OutlineCyanGlow),
            modifier = Modifier
                .widthIn(max = 560.dp)
                .fillMaxWidth()
        ) {
            Column(
                modifier = Modifier.padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(Icons.Rounded.Info, contentDescription = null, tint = NeonCyan, modifier = Modifier.size(18.dp))
                    Text(
                        text = "အသုံးပြုသူ ဒေတာ ခွဲခြားလုံခြုံမှု",
                        style = MaterialTheme.typography.titleSmall,
                        color = Color.White,
                        fontWeight = FontWeight.Bold
                    )
                }
                Text(
                    text = "• User တစ်ဦးချင်းစီ၏ ကိုယ်ပိုင် AssemblyAI / Groq API Key များကို Firebase UID အလိုက် ဖုန်းထဲတွင် AndroidKeyStore AES-256-GCM ဖြင့်သာ သီးသန့်သိမ်းဆည်းပါသည်။",
                    style = MaterialTheme.typography.bodySmall,
                    color = SoftBlueText
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceEvenly
                ) {
                    TextButton(
                        onClick = { showPrivacyDialog = true },
                        modifier = Modifier
                            .height(48.dp)
                            .testTag("privacy_policy_button")
                    ) {
                        Text("Privacy Policy", color = NeonCyan, fontWeight = FontWeight.SemiBold)
                    }
                    TextButton(
                        onClick = { showTermsDialog = true },
                        modifier = Modifier
                            .height(48.dp)
                            .testTag("terms_of_service_button")
                    ) {
                        Text("Terms of Service", color = NeonCyan, fontWeight = FontWeight.SemiBold)
                    }
                }
            }
        }
    }

    if (showPrivacyDialog) {
        AlertDialog(
            onDismissRequest = { showPrivacyDialog = false },
            containerColor = DarkBlueCard,
            title = { Text("NT Recap Privacy Policy", color = NeonCyan, fontWeight = FontWeight.Bold) },
            text = {
                Text(
                    text = "1. Google Sign-In မှ အခြေခံ Profile (UID, Email, Display Name, Photo URL) ကိုသာ User အကောင့် ခွဲခြားရန် Firebase Authentication နှင့် Firestore (/users/{uid}) တွင် သိမ်းဆည်းပါသည်။\n\n" +
                        "2. သင်၏ ကိုယ်ပိုင် API Key များကို Cloud Database သို့ မပို့ဘဲ မိမိဖုန်း၏ AndroidKeyStore ဖြင့် UID အလိုက် ကုဒ်ဝှက်သိမ်းဆည်းပါသည်။\n\n" +
                        "3. အခြား User များသည် သင်၏ Profile, Projects နှင့် API Key များကို ဝင်ရောက်ကြည့်ရှုခွင့် လုံးဝမရှိပါ။",
                    color = Color.White,
                    style = MaterialTheme.typography.bodySmall
                )
            },
            confirmButton = {
                TextButton(
                    onClick = { showPrivacyDialog = false },
                    modifier = Modifier.height(48.dp)
                ) {
                    Text("နားလည်ပါပြီ", color = NeonCyan)
                }
            }
        )
    }

    if (showTermsDialog) {
        AlertDialog(
            onDismissRequest = { showTermsDialog = false },
            containerColor = DarkBlueCard,
            title = { Text("NT Recap Terms of Service", color = NeonCyan, fontWeight = FontWeight.Bold) },
            text = {
                Text(
                    text = "1. အသုံးပြုသူတစ်ဦးချင်းစီသည် မိမိ၏ ကိုယ်ပိုင် AssemblyAI နှင့် Groq API Key များကို တာဝန်ယူအသုံးပြုရပါမည်။\n\n" +
                        "2. Free Quota နှင့် API Billing အားလုံးသည် သက်ဆိုင်ရာ Provider Account နှင့်သာ သက်ဆိုင်ပြီး NT Recap မှ Paid Upgrade အလိုအလျောက် ပြုလုပ်ခြင်း မရှိပါ။\n\n" +
                        "3. ဗီဒီယိုဖိုင်များနှင့် မူပိုင်ခွင့်ဆိုင်ရာ အကြောင်းအရာများသည် အသုံးပြုသူ၏ တာဝန်သာ ဖြစ်ပါသည်။",
                    color = Color.White,
                    style = MaterialTheme.typography.bodySmall
                )
            },
            confirmButton = {
                TextButton(
                    onClick = { showTermsDialog = false },
                    modifier = Modifier.height(48.dp)
                ) {
                    Text("သဘောတူပါသည်", color = NeonCyan)
                }
            }
        )
    }
}
