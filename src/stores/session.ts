import { computed, ref } from 'vue';
import { defineStore } from 'pinia';

export type PrototypeRole = 'USER' | 'ADMIN';

export const useSessionStore = defineStore('session', () => {
  const role = ref<PrototypeRole>('USER');
  const isAdmin = computed(() => role.value === 'ADMIN');

  function setRole(value: PrototypeRole): void {
    role.value = value;
  }

  return {
    role,
    isAdmin,
    setRole,
  };
});
