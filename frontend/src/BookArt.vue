<script setup>
// 每一条曲线从书脊延伸至页边。弧度逐层变化，翻起的书页沿同一条书脊旋转。
const leaves = Array.from({length: 25}, (_,i) => {
  const t = i / 24
  const l = 55 + t * 17
  const r = 578 - t * 16
  const y = 305 - t * 69
  const s = 393 - t * 28
  return {
    page: `M${l} ${y} l58 -167 Q${276 - 9*t} ${186 - 116*t} 377 ${s - 167}
      Q${480 + t * 5} ${186 - 110*t} ${r + 58} ${y-167} l-58 167
      Q${440+t*5} ${353-110*t} 319 ${s}
      Q${218-9*t} ${353-116*t} ${l} ${y}Z`,
    color: i === 24 ? '#e6eff8' : '#233f67',
  }
})
</script>
<template>
  <svg viewBox="0 0 690 490" class="book-art" aria-hidden="true">
    <g fill="none" stroke="#d4e5fe" stroke-width=".8">
      <path d="M42 358Q300 506 650 302" stroke-dasharray="2 6" opacity=".55"/>
      <path d="M133 78A245 245 0 0 1 592 247" stroke-dasharray="2 7" opacity=".5"/>
      <ellipse cx="341" cy="259" rx="364" ry="103" transform="rotate(-17 341 259)" opacity=".32"/>
    </g>
    <path d="M44 309l60-171 270 96 267-96-57 174-259 95q-10 4-19-1Z" fill="#152f53" stroke="#b4c9e3" stroke-width="2"/>
    <path v-for="(page,i) in leaves" :key="i" :d="page.page" :fill="page.color" stroke="#b7cce4" stroke-width="1.1" />
    <g stroke="#738db0" stroke-width="1" fill="none" opacity=".7">
      <path v-for="i in 15" :key="i" :d="`M${139-3*i} ${102+8.5*i}q108 5 168 73`"/>
      <path v-for="i in 15" :key="'r'+i" :d="`M${420-3*i} ${175+8.5*i}q83 -69 171 -71`"/>
    </g>
    <path d="M453 194q9-7 27-14l-48 142-8 31-11-10-19 18 11-28Z" fill="#efbf69"/>
    <g stroke="#d8e8ff" stroke-width="1.05">
      <path v-for="i in 21" :key="'turn'+i" fill="#30578b" :d="`M319 365 Q${313-i*1.25} ${223-i*2.9} ${159+i*5} ${188-i*4.6} l58 -167 Q${371-i*1.25} ${56-i*2.9} 377 198Z`"/>
      <path v-for="i in 22" :key="'flip'+i" fill="#254776" :d="`M319 365 Q${323+i*0.9} ${222-i*3.6} ${546-i*6.5} ${224-i*4.4} l58 -167 Q${381+i*0.9} ${55-i*3.6} 377 198Z`"/>
    </g>
    <g fill="#f3cc83">
      <circle cx="92" cy="197" r="4"/><circle cx="589" cy="116" r="4"/><circle cx="493" cy="403" r="4"/>
      <path d="M365 30q1 15 13 16-12 1-13 16-1-15-13-16 12-1 13-16M190 367q1 10 10 11-9 1-10 11-1-10-10-11 9-1 10-11"/>
    </g>
  </svg>
</template>
<style scoped>.book-art {display:block;overflow:visible;width:100%;pointer-events:none}</style>
