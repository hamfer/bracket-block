<!doctype html>
<html lang="en">
<!-- Bracket Block - Vue sample. All brace and string kinds: ( ) [ ] { } < > ' ' " " """ """ ` ` -->
<template>
  <main class="card" data-single='single'>
    <h1>Vue template with (braces) and {curly}</h1>
    <p>[square] and (round)</p>
    <ul>
      <li v-for="item in items" :key="item">{{ item }}</li>
    </ul>
    <button @click="handleClick(1 + 2)" />
  </main>
</template>

<script setup lang="ts">
type Props = { title: string; values: number[] };
const props = defineProps<Props>();
const count = 1 < 2 && 2 > 1;
const single = 'single';
const double = "double";
const template = `multiline
template literal`;
function handleClick(n: number): number {
  return n;
}
</script>

<style scoped>
.card {
  color: #333;
}
</style>
</html>
