package app.aaru.feature.welcome

import androidx.annotation.StringRes
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.InputTransformation
import androidx.compose.foundation.text.input.OutputTransformation
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.insert
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TextFieldLabelPosition
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.autofill.ContentType
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentType
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import app.aaru.design.AaruSpace
import app.aaru.design.AaruTheme
import app.aaru.design.OutlineButton

/** Email sign-in: send a code, type it in. The iPhone's `EmailSignInSheet`. */
@Composable
internal fun EmailSignInScreen(
    state: EmailSignInState,
    onSendCode: (email: String) -> Unit,
    onSignIn: (code: String) -> Unit,
    onStartOver: () -> Unit,
    onCancel: () -> Unit,
    modifier: Modifier = Modifier
) {
    val email = rememberTextFieldState(state.sentTo.orEmpty())
    // Scrolls, so the field and its button stay reachable at large text sizes.
    Column(
        modifier
            .fillMaxSize()
            .background(AaruTheme.colors.paper)
            .safeDrawingPadding()
            .verticalScroll(rememberScrollState()),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        TextButton(onClick = onCancel, modifier = Modifier.align(Alignment.Start).padding(AaruSpace.small)) {
            Text(stringResource(R.string.email_cancel), style = MaterialTheme.typography.bodyLarge)
        }
        Column(
            Modifier
                .widthIn(max = 560.dp)
                .padding(horizontal = AaruSpace.xxlarge)
                .padding(bottom = AaruSpace.xxlarge),
            verticalArrangement = Arrangement.spacedBy(AaruSpace.xlarge)
        ) {
            // Each step keeps its own field, and takes the keyboard when it opens.
            key(state.sentTo) {
                if (state.sentTo == null) {
                    AddressStep(state, email) { onSendCode(email.text.toString().trim()) }
                } else {
                    CodeStep(state, state.sentTo, onSignIn, onStartOver)
                }
            }
        }
    }
}

@Composable
private fun AddressStep(state: EmailSignInState, email: TextFieldState, onSend: () -> Unit) {
    Heading(stringResource(R.string.email_title), stringResource(R.string.email_body))
    Field(
        email,
        label = R.string.email_label,
        example = R.string.email_example,
        problem = state.problem,
        content = ContentType.EmailAddress,
        keyboard = KeyboardOptions(
            capitalization = KeyboardCapitalization.None,
            autoCorrectEnabled = false,
            keyboardType = KeyboardType.Email,
            imeAction = ImeAction.Send
        ),
        onSubmit = { if ("@" in email.text) onSend() }
    )
    OutlineButton(
        stringResource(R.string.email_send),
        onClick = onSend,
        enabled = "@" in email.text,
        working = state.working
    )
}

@Composable
private fun CodeStep(state: EmailSignInState, sentTo: String, onSignIn: (String) -> Unit, onStartOver: () -> Unit) {
    val code = rememberTextFieldState()
    val complete = code.text.length == CODE_LENGTH
    Heading(stringResource(R.string.email_sent_title), stringResource(R.string.email_sent_body, sentTo))
    Field(
        code,
        label = R.string.email_code_label,
        example = R.string.email_code_example,
        problem = state.problem,
        content = ContentType.SmsOtpCode,
        keyboard = KeyboardOptions(keyboardType = KeyboardType.Number, imeAction = ImeAction.Go),
        onSubmit = { if (complete) onSignIn(code.text.toString()) },
        input = SixDigits,
        output = InTwoHalves
    )
    OutlineButton(
        stringResource(R.string.email_sign_in),
        onClick = { onSignIn(code.text.toString()) },
        enabled = complete,
        working = state.working
    )
    TextButton(onClick = onStartOver, modifier = Modifier.fillMaxWidth()) {
        Text(
            stringResource(R.string.email_start_over),
            style = MaterialTheme.typography.bodyMedium,
            textAlign = TextAlign.Center
        )
    }
}

@Composable
private fun Heading(title: String, body: String) {
    Text(
        title,
        modifier = Modifier.semantics { heading() },
        style = MaterialTheme.typography.headlineMedium,
        fontWeight = FontWeight.Medium,
        color = AaruTheme.colors.ink
    )
    Text(body, style = MaterialTheme.typography.bodyLarge, color = AaruTheme.colors.muted)
}

/** Label above the input, error below it. */
@Composable
private fun Field(
    text: TextFieldState,
    @StringRes label: Int,
    @StringRes example: Int,
    problem: SignInProblem?,
    content: ContentType,
    keyboard: KeyboardOptions,
    onSubmit: () -> Unit,
    input: InputTransformation? = null,
    output: OutputTransformation? = null
) {
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { focus.requestFocus() }
    OutlinedTextField(
        state = text,
        modifier = Modifier
            .fillMaxWidth()
            .focusRequester(focus)
            .semantics { contentType = content },
        labelPosition = TextFieldLabelPosition.Above(),
        label = { Text(stringResource(label)) },
        placeholder = { Text(stringResource(example)) },
        supportingText = problem?.let {
            { Text(it.words(), Modifier.semantics { liveRegion = LiveRegionMode.Polite }) }
        },
        isError = problem != null,
        inputTransformation = input,
        outputTransformation = output,
        keyboardOptions = keyboard,
        onKeyboardAction = { onSubmit() },
        lineLimits = TextFieldLineLimits.SingleLine,
        shape = MaterialTheme.shapes.medium
    )
}

@Composable
private fun SignInProblem.words(): String = when (this) {
    is SignInProblem.Refused -> message
    SignInProblem.Offline -> stringResource(R.string.email_offline)
    SignInProblem.Unknown -> stringResource(R.string.email_failed)
}

/** Keeps the digits of whatever is typed or pasted: the email writes the code as "123 456". */
private val SixDigits = InputTransformation {
    val typed = asCharSequence().toString()
    val digits = typed
        .mapNotNull { it.digitToIntOrNull() }
        .take(CODE_LENGTH)
        .joinToString("")
    if (digits != typed) replace(0, length, digits)
}

private val InTwoHalves = OutputTransformation { if (length > CODE_LENGTH / 2) insert(CODE_LENGTH / 2, " ") }

private const val CODE_LENGTH = 6

@Preview
@Composable
private fun AddressPreview() = AaruTheme { EmailSignInScreen(EmailSignInState(), {}, {}, {}, {}) }

@Preview
@Composable
private fun CodePreview() = AaruTheme {
    EmailSignInScreen(EmailSignInState(sentTo = "you@example.com"), {}, {}, {}, {})
}
