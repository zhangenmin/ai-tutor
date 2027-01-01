<script setup lang="ts">
import { DataAnalysis } from '@element-plus/icons-vue'
import ModulePlaceholder from '@/components/ModulePlaceholder.vue'
</script>

<template>
  <ModulePlaceholder
    eyebrow="LEARNING ANALYTICS"
    title="学习报告"
    description="面向教师、家长与学生生成周期性的学情分析报告，涵盖学习时长、知识点掌握度、错题分布与下一阶段学习建议。"
    :icon="DataAnalysis"
    stage="第二阶段规划"
    backend-module="ai-tutor-learning / ai-tutor-ai"
    :features="[
      '周报 / 月报：学习时长、作业完成率与正确率趋势',
      '知识点掌握度雷达图与薄弱点排行',
      '错题分布分析与提分空间评估',
      'AI 生成个性化学习建议与提升路径',
      '报告导出与家长端分享',
    ]"
    next-step="第二阶段先实现学习统计聚合接口与图表展示，第三阶段再接入 AI 生成总结性评语与提升建议。"
  />
</template>
