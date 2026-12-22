<script setup lang="ts">
import { cn } from "@/lib/utils"
import { Primitive } from "reka-ui"
import { buttonVariants } from "."

const props = defineProps({
  as: { type: [String, Object, Function], default: "button" },
  asChild: Boolean,
  variant: String,
  size: String,
  class: [String, Object, Array],
})
</script>

<template>
  <Primitive
    data-slot="button"
    :data-variant="variant"
    :data-size="size"
    :as="as"
    :as-child="asChild"
    :class="cn(buttonVariants({ variant, size }), props.class)"
  >
    <slot />
  </Primitive>
</template>

