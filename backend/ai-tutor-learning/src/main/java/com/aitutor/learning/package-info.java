/**
 * 学习业务域模块（ai-tutor-learning）。
 *
 * <p>第一阶段只提供模块骨架、装配声明与演进边界，不提前创建业务表或接口：
 * <ul>
 *     <li>第二阶段：科目、知识点、题库、作业、错题本、学习报告等核心学习业务；</li>
 *     <li>第三阶段：接入 ai-tutor-ai 提供的出题、批改、学情分析能力；</li>
 *     <li>依赖方向：依赖 ai-tutor-common，按需依赖 ai-tutor-student / ai-tutor-ai / ai-tutor-file，
 *         禁止反向依赖 ai-tutor-web。</li>
 * </ul>
 */
package com.aitutor.learning;
