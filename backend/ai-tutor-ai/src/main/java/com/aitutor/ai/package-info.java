/**
 * AI 能力模块（ai-tutor-ai）。
 *
 * <p>第一阶段只提供统一配置绑定与模块声明，不调用任何模型、不内置 API Key：
 * <ul>
 *     <li>第二阶段起提供统一的模型网关抽象（对话、结构化输出、流式输出）；</li>
 *     <li>承载智能出题、作业批改、学情分析等 Prompt 模板与编排逻辑；</li>
 *     <li>模型接入参数全部来自环境变量（AI_PROVIDER / AI_BASE_URL / AI_API_KEY / AI_MODEL），
 *         禁止写入源码或配置文件。</li>
 * </ul>
 */
package com.aitutor.ai;
