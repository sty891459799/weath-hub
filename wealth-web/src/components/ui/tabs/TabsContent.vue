<script setup lang="ts">
import { reactiveOmit } from "@vueuse/core"
import { cn } from "@/lib/utils"
import { TabsContent } from "reka-ui"

const props = defineProps({ value: { type: String, required: true }, class: [String, Object, Array] })

const delegatedProps = reactiveOmit(props, "class")
</script>

<template>
  <TabsContent
    data-slot="tabs-content"
    :class="cn('flex-1 outline-none', props.class)"
    v-bind="delegatedProps"
  >
    <slot />
  </TabsContent>
</template>
