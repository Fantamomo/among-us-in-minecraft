package com.fantamomo.mc.amongus.ai

import ai.koog.prompt.executor.clients.LLMClient
import ai.koog.prompt.executor.clients.anthropic.AnthropicClientSettings
import ai.koog.prompt.executor.clients.anthropic.AnthropicLLMClient
import ai.koog.prompt.executor.clients.openai.OpenAIClientSettings
import ai.koog.prompt.executor.clients.openai.OpenAILLMClient
import ai.koog.prompt.executor.clients.openrouter.OpenRouterClientSettings
import ai.koog.prompt.executor.clients.openrouter.OpenRouterLLMClient
import ai.koog.prompt.executor.ollama.client.OllamaClient
import ai.koog.prompt.llm.LLMProvider
import com.fantamomo.mc.amongus.data.AmongUsConfig
import com.fantamomo.mc.amongus.data.AmongUsConfig.AI.Provider as ProviderConfig

// There are currently only OpenRouter and OpenAI supported
// this is because every provider has its own API Endpoints and configuration
// and while we have all clients in the classpath, we need to create for each provider its subset of config options
// which is just not feasible, but will be added in the future (hopefully)
enum class AiProvider(val llm: LLMProvider) {
    OpenRouter(LLMProvider.OpenRouter) {
        private val defaultConfig = OpenRouterClientSettings()
        override fun createClient(key: String, baseUrl: String?): LLMClient {
            val config = OpenRouterClientSettings(
                baseUrl = baseUrl ?: defaultConfig.baseUrl,
                chatCompletionsPath = ProviderConfig.chatCompletionsPath.validOrNull()
                    ?: defaultConfig.chatCompletionsPath,
                modelsPath = ProviderConfig.modelPath.validOrNull() ?: "api/v1/models",
                embeddingsPath = ProviderConfig.embeddingsPath.validOrNull() ?: "api/v1/embeddings"
            )
            return OpenRouterLLMClient(key, config)
        }
    },
    OpenAI(LLMProvider.OpenAI) {
        private val defaultConfig = OpenAIClientSettings()
        override fun createClient(key: String, baseUrl: String?): LLMClient {
            val config = OpenAIClientSettings(
                baseUrl = baseUrl ?: defaultConfig.baseUrl,
                chatCompletionsPath = ProviderConfig.chatCompletionsPath.validOrNull()
                    ?: defaultConfig.chatCompletionsPath,
                responsesAPIPath = ProviderConfig.responsesAPIPath.validOrNull() ?: defaultConfig.responsesAPIPath,
                embeddingsPath = ProviderConfig.embeddingsPath.validOrNull() ?: defaultConfig.embeddingsPath,
                moderationsPath = ProviderConfig.moderationsPath.validOrNull() ?: defaultConfig.moderationsPath,
                modelsPath = ProviderConfig.modelsPath.validOrNull() ?: defaultConfig.modelsPath,
            )
            return OpenAILLMClient(key, config)
        }
    },

//        Anthropic(LLMProvider.Anthropic) {
//        private val defaultConfig = AnthropicClientSettings()
//        override fun createClient(key: String, baseUrl: String?): LLMClient {
//            val config = AnthropicClientSettings(
//                baseUrl = baseUrl ?: defaultConfig.baseUrl,
//                modelVersionsMap = ProviderConfig.modelVersionsMap,
//                apiVersion = TODO(),
//                messagesPath = TODO(),
//                modelsPath = TODO(),
//            )
//            return AnthropicLLMClient(key, config)
//        }
//    },
    ;

    open fun canBeUsed(): Boolean = true

    abstract fun createClient(
        key: String,
        baseUrl: String?
    ): LLMClient

    companion object {
        fun getOrNull(id: String): AiProvider? = entries.find { it.llm.id.equals(id, true) }

        private fun String.validOrNull(): String? = ifBlank { null }
    }
}