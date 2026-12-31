<script setup>
import {ref} from 'vue'
import {Eye, EyeOff, LockKeyhole} from 'lucide-vue-next'
const value = defineModel({type:String, required:true})
defineProps({
  id: String, label: String, placeholder: String, disabled: Boolean,
  autocomplete: {type:String, default:'new-password'}
})
const visible = ref(false)
</script>
<template>
  <div class="field-head">
    <label :for="id">{{label}}</label>
    <slot/>
  </div>
  <div class="field">
    <LockKeyhole :size="19" aria-hidden="true"/>
    <input :id="id" :name="id" v-model="value" :type="visible?'text':'password'" :disabled="disabled"
           :autocomplete="autocomplete" :placeholder="placeholder" autocapitalize="none"
           :spellcheck="false" maxlength="128" required>
    <button type="button" class="icon-btn" :disabled="disabled" :aria-label="(visible?'隐藏':'显示') + label"
            @click="visible=!visible"><EyeOff v-if="visible" :size="18"/><Eye v-else :size="18"/></button>
  </div>
</template>
