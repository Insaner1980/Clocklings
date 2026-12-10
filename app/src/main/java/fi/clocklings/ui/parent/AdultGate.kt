package fi.clocklings.ui.parent

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.error
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import fi.clocklings.R
import fi.clocklings.ui.components.ButtonKind
import fi.clocklings.ui.components.SkButton
import fi.clocklings.ui.theme.SkColors
import fi.clocklings.ui.theme.SkDimens
import fi.clocklings.ui.theme.SkShapes
import fi.clocklings.ui.theme.SkType
import kotlin.random.Random

/** A grown-up check: multiply two numbers. A usability boundary, not age verification. */
@Composable
internal fun AdultGate(
    onContinue: () -> Unit,
    onCancel: () -> Unit,
    nextInt: (Int, Int) -> Int = Random.Default::nextInt,
    enabled: Boolean = true,
) {
    var question by remember { mutableStateOf(newGateQuestion(nextInt)) }
    var answer by remember { mutableStateOf("") }
    var failed by remember { mutableStateOf(false) }
    val submit = submit@{
        if (!enabled) return@submit
        val value = answer.toIntOrNull() ?: return@submit
        if (value == question.product) {
            onContinue()
        } else {
            answer = ""
            question = newGateQuestion(nextInt, question.product)
            failed = true
        }
    }
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(SkDimens.GapScreen)) {
        Text(
            stringResource(R.string.parent_gate_instruction, question.first, question.second),
            style = SkType.Body,
        )
        val answerLabel = stringResource(R.string.parent_gate_answer)
        Text(answerLabel, style = SkType.Body)
        GateAnswerField(
            answer,
            answerLabel,
            failed,
            submit,
            onValueChange = {
                answer = it.filter(Char::isDigit).take(GATE_ANSWER_LENGTH)
                failed = false
            },
        )
        SkButton(
            stringResource(R.string.parent_continue),
            submit,
            Modifier.fillMaxWidth(),
            kind = ButtonKind.PRIMARY,
            enabled = enabled && answer.isNotEmpty(),
        )
        SkButton(stringResource(R.string.parent_cancel), onCancel, Modifier.fillMaxWidth())
    }
}

@Composable
private fun GateAnswerField(
    answer: String,
    label: String,
    failed: Boolean,
    onSubmit: () -> Unit,
    onValueChange: (String) -> Unit,
) {
    val errorMessage = stringResource(R.string.parent_gate_error)
    OutlinedTextField(
        value = answer,
        onValueChange = onValueChange,
        modifier =
            Modifier.fillMaxWidth().semantics {
                contentDescription = label
                if (failed) error(errorMessage)
            },
        isError = failed,
        shape = SkShapes.Field,
        supportingText =
            if (failed) {
                {
                    Text(
                        errorMessage,
                        style = SkType.Small,
                        color = SkColors.Danger,
                        modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
                    )
                }
            } else {
                null
            },
        colors =
            OutlinedTextFieldDefaults.colors(
                focusedContainerColor = SkColors.Surface,
                unfocusedContainerColor = SkColors.Surface,
                errorContainerColor = SkColors.Surface,
                focusedBorderColor = SkColors.Primary,
                unfocusedBorderColor = SkColors.FieldOutline,
                errorBorderColor = SkColors.Danger,
            ),
        textStyle = SkType.Body,
        singleLine = true,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number, imeAction = ImeAction.Done),
        keyboardActions = KeyboardActions(onDone = { onSubmit() }),
    )
}

private data class GateQuestion(
    val first: Int,
    val second: Int,
) {
    val product: Int get() = first * second
}

private fun newGateQuestion(
    nextInt: (Int, Int) -> Int,
    previousProduct: Int? = null,
): GateQuestion {
    var question: GateQuestion
    do {
        question =
            GateQuestion(
                nextInt(GATE_FIRST_MIN, GATE_FIRST_MAX_EXCLUSIVE),
                nextInt(GATE_SECOND_MIN, GATE_SECOND_MAX_EXCLUSIVE),
            )
    } while (question.product == previousProduct)
    return question
}

private const val GATE_ANSWER_LENGTH = 3
private const val GATE_FIRST_MIN = 12
private const val GATE_FIRST_MAX_EXCLUSIVE = 30
private const val GATE_SECOND_MIN = 3
private const val GATE_SECOND_MAX_EXCLUSIVE = 10
