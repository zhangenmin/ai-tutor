<script setup lang="ts">
import { Notebook } from '@element-plus/icons-vue'
import ModulePlaceholder from '@/components/ModulePlaceholder.vue'
</script>

<template>
  <ModulePlaceholder
    eyebrow="WRONG ANSWER BOOK"
    title="错题本"
    description="自动归档作业与练习中的错题，按知识点与错因分类，支持艾宾浩斯式复习提醒与针对性巩固练习。"
    :icon="Notebook"
    stage="第二阶段规划"
    backend-module="ai-tutor-learning"
    :features="[
      '错题自动归档：来源、知识点、错因与难度标注',
      '按学生 / 科目 / 知识点 / 掌握状态多维筛选',
      '错题重做与二次订正记录',
      '复习计划与到期提醒',
      '一键生成同类巩固练习（联动智能出题）',
    ]"
    next-step="第二阶段随作业与题库一起实现错题表结构与归档流程，后续再引入复习调度策略。"
  />
</template>
