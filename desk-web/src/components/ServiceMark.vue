<template>
  <span class="service-mark" aria-hidden="true"
    ><svg
      viewBox="0 0 24 24"
      fill="none"
      stroke="currentColor"
      stroke-width="1.7"
      stroke-linecap="round"
      stroke-linejoin="round"
    >
      <path
        d="M4 13v-2a8 8 0 0 1 16 0v4a4 4 0 0 1-4 4h-3M4 12h2a2 2 0 0 1 2 2v1a2 2 0 0 1-4 0v-3Zm16 0h-2a2 2 0 0 0-2 2v1a2 2 0 0 0 4 0v-3Z"
      /></svg
  ></span>
</template>
<style scoped>
.service-mark {
  display: inline-grid;
  flex: none;
  place-items: center;
  width: var(--mark-size, 36px);
  aspect-ratio: 1;
  border-radius: 33%;
  color: white;
  background: linear-gradient(145deg, #8375cf, #5b4aa2);
  box-shadow: inset 0 1px 0 #ffffff45;
}
.service-mark svg {
  width: 63%;
  height: 63%;
}
</style>
