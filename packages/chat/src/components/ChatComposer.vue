<script setup lang="ts">
import { Button, Input } from 'ant-design-vue';

withDefaults(
  defineProps<{
    modelValue: string;
    disabled?: boolean;
    loading?: boolean;
    placeholder?: string;
    sendText?: string;
  }>(),
  {
    disabled: false,
    loading: false,
    placeholder: '输入问题，Enter 发送',
    sendText: '发送',
  },
);

const emit = defineEmits<{
  'update:modelValue': [value: string];
  send: [];
}>();
</script>

<template>
  <div class="ai-chat-composer">
    <Input
      :disabled="disabled"
      :placeholder="placeholder"
      :value="modelValue"
      @update:value="(value: string) => emit('update:modelValue', value)"
      @press-enter="emit('send')"
    />
    <Button :disabled="disabled" :loading="loading" type="primary" @click="emit('send')">
      {{ sendText }}
    </Button>
  </div>
</template>

<style scoped>
.ai-chat-composer {
  display: flex;
  gap: 8px;
  align-items: center;
  margin-top: 12px;
}
</style>
