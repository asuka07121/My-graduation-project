<script setup>
// 固定种子让铅笔排线在各次渲染中保持相同。
let seed=167
const r=()=> (seed=seed*16807%2147483647)/2147483647
const reflections=Array.from({length:72},()=> 'M'+(26+r()*409)+' '+(131+r()*14)+'h'+(r()*26))
const trees=[[40,130,.47],[92,132,.9],[132,130,.56],[350,130,.58],[408,130,.87],[455,131,.42]]
const leaves=Array.from({length:130},(_,i)=>{
 const angle=i*2.39996,radius=Math.sqrt(r())
 const x=radius*Math.sin(angle)*33,y=-49+radius*Math.cos(angle)*43
 return {x,y,w:2+r()*5,opacity:.24+r()*.53}
})
</script>
<template>
<svg viewBox="0 0 490 154" fill="none" aria-hidden="true" class="academy">
 <defs>
  <pattern id="hatch" width="3" height="4" patternUnits="userSpaceOnUse" patternTransform="rotate(32)">
   <path d="M0 0V4" stroke="currentColor" stroke-width="1.2"/>
  </pattern>
  <g id="pine" stroke="currentColor" stroke-width=".95" stroke-linecap="round">
    <path d="M0 2L-1-69M0-27l18-22M-1-22l-24-29M-1-45L9-63M-1-40l-11-21M-8-30l-1-13M11-42l10-4M2-31l5-17"/>
    <g v-for="(p,i) in leaves" :key="i" :transform="'translate('+p.x+' '+p.y+')'" :opacity="p.opacity">
      <path :d="'M0 0l'+p.w+' -4m-3 6l5 -4m-7 3l-2 1m3-6l2 -2'"/>
    </g>
  </g>
  <g id="bay" stroke="currentColor">
    <rect x="0" y="0" width="10" height="25" fill="url(#hatch)" opacity=".56"/>
    <path d="M-1 0H11M0 0v25h10V0M5 0v25M0 8h10M0 16h10M-1 26h12"/>
  </g>
  <g id="pillar" stroke="currentColor" fill="var(--surface,#fdfcf9)">
   <path d="M-5 0H5V2H-5ZM-4 3H4V5H-4ZM-3 5H3L4 41H-4ZM-5 41H5V44H-5Z"/>
   <path d="M1 5L2 41M-1 5V41" opacity=".64"/>
  </g>
 </defs>
 <circle cx="322" cy="54" r="29" fill="#e4bf80" opacity=".7"/>
 <g stroke="currentColor" stroke-linejoin="round" stroke-linecap="round" stroke-width=".9">
  <g opacity=".44">
   <path d="M7 106Q28 102 48 92T93 85L153 109M344 102L384 91 396 93 432 79 455 88 486 101"/>
   <path d="M26 76H75M46 72h46m6 0h10M305 42h68m4 0h15M349 39h23M110 47h57m-40-3h24m204 20h96M46 100h68"/>
   <path v-for="i in 6" :key="i" :d="'M'+(30+i*4)+' '+(99+i*4)+'h102M356 '+(96+i*5)+'h'+(108-i*4)"/>
  </g>
  <path d="M166 34q5-1 8 3q1-5 7-6M183 26q4-1 6 2q1-3 5-4M159 25q3 0 5 2q1-3 4-3" stroke-width="1.4"/>
  <g v-for="side in [0,1]" :key="side" :transform="side?'translate(490 0) scale(-1 1)':''" fill="var(--surface,#fdfcf9)">
    <path d="M120 130V81H196V130ZM112 81L137 67H207V81Z"/>
    <path d="M112 81L137 67H207V81Z" fill="url(#hatch)" opacity=".66"/>
    <path d="M115 83h89M118 86h85M120 89h86M119 122h77m-77 3h80m-81 4h81" fill="none"/>
    <use v-for="i in 4" :key="i" href="#bay" :x="108+i*18" y="93"/>
  </g>
  <path d="M209 70V57H281V70M205 56H285M208 53H282M210 51Q212 24 240 20H250Q278 24 280 51Z" fill="var(--surface,#fdfcf9)"/>
  <path d="M211 51Q212 24 240 20H250Q278 24 280 51Z" fill="url(#hatch)" opacity=".46"/>
  <path v-for="i in 7" :key="i" :d="'M'+(241+i)+' 20Q'+(245+(i-4)*8)+' 28 '+(245+(i-4)*9)+' 51'"/>
  <path d="M239 20V11H251V20M238 11L245 6 252 11ZM245 6V1M242 14v4m3-4v4m3-4v4M209 59H281"/>
  <path v-for="i in 13" :key="i" :d="'M'+(210+i*5)+' 59v10'"/>
  <path d="M186 129V75L245 54 304 75V129Z" fill="var(--surface,#fdfcf9)"/>
  <path d="M183 74L245 52 307 74ZM194 72L245 55 296 72ZM184 77H306M188 81H302M188 83H302"/>
  <circle cx="245" cy="65" r="4"/>
  <rect x="190" y="84" width="110" height="43" fill="url(#hatch)" opacity=".72"/>
  <path d="M239 127V98Q245 90 251 98V127M245 95v32"/>
  <use v-for="i in 6" :key="i" href="#pillar" :x="171.5+i*21" y="83"/>
  <path d="M188 127H302M181 130H309M175 133H315M169 136H321M7 132H155M332 132H480"/>
  <g v-for="(t,i) in trees" :key="i" :transform="'translate('+t[0]+' '+t[1]+') scale('+t[2]+')'"><use href="#pine"/></g>
  <path v-for="(line,i) in reflections" :key="i" opacity=".52" :d="line"/>
 </g>
</svg>
</template>
<style scoped>.academy{color:#57769b;display:block}</style>
