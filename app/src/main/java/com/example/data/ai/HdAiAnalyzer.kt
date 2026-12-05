package com.example.data.ai

import android.graphics.Bitmap
import android.util.Log
import com.example.domain.model.ChartVisionResult
import com.example.domain.model.FullTradingAnalysis
import com.example.domain.model.SignalDirection
import com.google.firebase.Firebase
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.Schema
import com.google.firebase.ai.type.content
import com.google.firebase.ai.type.generationConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.withTimeout
import org.json.JSONObject

data class AiChartInspectionResult(
    val detectedAsset: String,
    val detectedTimeframe: String,
    val visualDirectionBias: String, // UP, DOWN, WAIT
    val structureNotes: String,
    val bengaliExplanation: String
)

/**
 * HD AI V7 powered by Firebase AI Logic (gemini-2.5-flash).
 * Strictly explains the structured output of EnsemblePredictionEngine in simple Bengali:
 * - Short analysis
 * - Detailed analysis
 * - Why UP / Why DOWN / Why WAIT
 * - Market condition & risk warning
 * - Missing confirmation explanation
 * Never invents probabilities or alters the model's signal.
 */
class HdAiAnalyzer {

    companion object {
        private const val TAG = "HdAiAnalyzerV7"
    }

    private val inspectionSchema = Schema.obj(
        properties = mapOf(
            "detectedAsset" to Schema.string(description = "Visible asset pair/ticker on screen if clearly legible, else 'UNKNOWN'"),
            "detectedTimeframe" to Schema.string(description = "Visible chart timeframe like 30s, 1m, 5m, 15m if clearly legible, else 'UNKNOWN'"),
            "visualDirectionBias" to Schema.enumeration(
                values = listOf("UP", "DOWN", "WAIT"),
                description = "Visual chart direction bias; use WAIT if unclear or consolidating"
            ),
            "structureNotes" to Schema.string(description = "Concise English technical/SMC summary based strictly on visible evidence"),
            "bengaliExplanation" to Schema.string(description = "Natural, clear Bengali explanation of the visible chart structure and risk")
        )
    )

    private val explainSchema = Schema.obj(
        properties = mapOf(
            "shortAnalysisBn" to Schema.string(description = "1-2 sentence concise Bengali summary"),
            "whySignalBn" to Schema.string(description = "Clear Bengali explanation of Why UP, Why DOWN, or Why WAIT based strictly on engine evidence"),
            "marketAndRiskBn" to Schema.string(description = "Market regime, missing confirmations, and risk warning in simple Bengali")
        )
    )

    private val inspectionModel by lazy {
        Firebase.ai.generativeModel(
            modelName = "gemini-2.5-flash",
            generationConfig = generationConfig {
                responseMimeType = "application/json"
                responseSchema = inspectionSchema
            }
        )
    }

    private val explainModel by lazy {
        Firebase.ai.generativeModel(
            modelName = "gemini-2.5-flash",
            generationConfig = generationConfig {
                responseMimeType = "application/json"
                responseSchema = explainSchema
            }
        )
    }

    suspend fun inspectCapturedChart(
        bitmap: Bitmap,
        cvResult: ChartVisionResult
    ): Result<AiChartInspectionResult> {
        return try {
            val scaled = scaleForUpload(bitmap)
            val prompt = """
                You are HD AI V7, the visual reader inside HD TRADING PRO BOT V7.
                Inspect this trading chart screenshot alongside on-device CV metrics:
                - Chart detected: ${cvResult.chartDetected}
                - Green candle bodies: ${cvResult.greenCandleColumns}, Red candle bodies: ${cvResult.redCandleColumns}
                - Visual slope: ${"%.3f".format(cvResult.visualTrendSlope)}
                - Clarity score: ${"%.2f".format(cvResult.clarityScore)}

                STRICT RULES:
                1. NEVER invent or guess numerical OHLC prices or win-rate percentages.
                2. Read the exact asset name (including "(OTC)" if shown) and timeframe if clearly visible.
                3. If the chart is unclear, absent, or contradictory, set visualDirectionBias to WAIT.
                4. Write bengaliExplanation in simple, clear Bengali (বাংলা), never promising guaranteed profit.
            """.trimIndent()

            val response = withTimeout(12_000L) {
                inspectionModel.generateContent(
                    content {
                        image(scaled)
                        text(prompt)
                    }
                )
            }

            val raw = response.text ?: throw IllegalStateException("HD AI returned an empty response.")
            val json = JSONObject(raw)
            Result.success(
                AiChartInspectionResult(
                    detectedAsset = json.optString("detectedAsset", "UNKNOWN"),
                    detectedTimeframe = json.optString("detectedTimeframe", "UNKNOWN"),
                    visualDirectionBias = json.optString("visualDirectionBias", "WAIT"),
                    structureNotes = json.optString("structureNotes", "Visual inspection completed."),
                    bengaliExplanation = json.optString(
                        "bengaliExplanation",
                        "চার্টটি দৃশ্যমানভাবে পর্যবেক্ষণ করা হয়েছে। নিশ্চিত সিদ্ধান্তের জন্য স্পষ্ট ক্যান্ডেল কনফার্মেশন প্রয়োজন।"
                    )
                )
            )
        } catch (e: TimeoutCancellationException) {
            Log.e(TAG, "HD AI visual inspection timed out", e)
            Result.failure(IllegalStateException("HD AI analysis timed out after 12 seconds."))
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "HD AI visual inspection failed", e)
            Result.failure(e)
        }
    }

    suspend fun generateBengaliExplanation(analysis: FullTradingAnalysis): Result<String> {
        return try {
            val prob = analysis.nextCandleProbability
            val whyHeader = when (analysis.signalDirection) {
                SignalDirection.UP -> "কেন UP (${analysis.directionalModeLabel})"
                SignalDirection.DOWN -> "কেন DOWN (${analysis.directionalModeLabel})"
                SignalDirection.WAIT -> "কেন WAIT"
            }

            val prompt = """
                You are HD AI V7 for HD TRADING PRO BOT V7.
                Explain the following structured output from our calibrated ML ensemble in warm, natural, expressive conversational Bengali (বাংলা) like a caring human trading mentor speaking aloud — never robotic.
                STRICT RULES:
                - Do NOT change the signal (${analysis.signalTier.label}) or invent new probabilities.
                - Use exact probabilities: UP=${prob.upProbability}%, DOWN=${prob.downProbability}%, NEUTRAL=${prob.neutralProbability}%.
                - Never guarantee a winning trade.

                Asset: ${analysis.asset} (${analysis.marketType}) | TF: ${analysis.timeframe}
                Model: ${analysis.modelName} v${analysis.modelVersion}
                Signal Tier: ${analysis.signalTier.label} (${analysis.directionalModeLabel})
                Market Regime: ${analysis.regimeReport?.primaryRegime?.label ?: "Unknown"} (${analysis.regimeReport?.reason ?: ""})
                Supporting Evidence: ${analysis.explainability?.positiveEvidence?.joinToString("; ") ?: "N/A"}
                Opposing / Missing Evidence: ${analysis.explainability?.negativeEvidence?.joinToString("; ") ?: "N/A"}
                Risk Notes: ${analysis.riskValidation.reasons.joinToString("; ")}
            """.trimIndent()

            val response = withTimeout(30_000L) {
                explainModel.generateContent(prompt)
            }
            val raw = response.text ?: throw IllegalStateException("HD AI returned empty explanation.")
            val json = JSONObject(raw)
            val shortBn = json.optString("shortAnalysisBn")
            val whyBn = json.optString("whySignalBn")
            val riskBn = json.optString("marketAndRiskBn")

            val formatted = buildString {
                if (shortBn.isNotBlank()) append("সংক্ষিপ্ত বিশ্লেষণ: $shortBn
")
                if (whyBn.isNotBlank()) append("$whyHeader: $whyBn
")
                if (riskBn.isNotBlank()) append("মার্কেট ও ঝুঁকি সতর্কতা: $riskBn")
            }.trim().ifBlank { analysis.bengaliExplanation }

            Result.success(formatted)
        } catch (e: TimeoutCancellationException) {
            Log.e(TAG, "HD AI Bengali explanation timed out", e)
            Result.failure(IllegalStateException("Bengali explanation timed out (using offline V7 explanation)."))
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "HD AI Bengali explanation failed", e)
            Result.failure(e)
        }
    }

    private fun scaleForUpload(bitmap: Bitmap): Bitmap {
        val maxDim = 1080
        val w = bitmap.width
        val h = bitmap.height
        if (w <= maxDim && h <= maxDim) return bitmap
        val ratio = maxDim.toFloat() / maxOf(w, h).toFloat()
        return Bitmap.createScaledBitmap(
            bitmap,
            (w * ratio).toInt().coerceAtLeast(1),
            (h * ratio).toInt().coerceAtLeast(1),
            true
        )
    }
}
