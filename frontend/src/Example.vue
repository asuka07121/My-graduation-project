<script setup>
import { ArrowLeft, ArrowRight } from 'lucide-vue-next'
import Reading from './Reading.vue'
import Brand from './Brand.vue'
import {useStudy} from './store.js'
const study=useStudy()
const sample={
  mode:'RAG',documentName:'操作系统学习笔记.pdf',
  question:'操作系统中死锁的四个必要条件是什么？',
  answer:'死锁的四个必要条件是互斥、请求并保持、不可剥夺和循环等待。 [2]\n\n1. **互斥**　同一资源在同一时刻只能由一个进程使用。\n2. **请求并保持**　进程持有已有的资源，同时请求其他资源。\n3. **不可剥夺**　已分配的资源只能由占用它的进程主动释放。\n4. **循环等待**　多个进程形成一条相互等待资源的环路。\n\n注意，四个条件同时具备，并不意味着系统必然已经发生死锁。破坏其中任一条件，就可以预防死锁。 [2]',
  citations:[{ number:2, pageNumber:1, chunkNumber:2, score:0.7170826441622723, content:'进程的三个基本状态是就绪、运行和阻塞。就绪表示除处理器外，运行所需条件已经具备；运行表示正在处理器上执行；阻塞表示等待某个事件，例如输入输出完成。阻塞进程在等待事件发生后通常先进入就绪状态。测试问题：输入输出完成后，阻塞进程通常进入什么状态？\n\n三、死锁的必要条件\n产生死锁的四个必要条件是互斥、请求并保持、不可剥夺和循环等待。预防死锁可以通过破坏其中至少一个必要条件实现。四个条件同时具备，并不意味着系统必然已经发生死锁。测试问题：死锁的四个必要条件是什么？'}],
}
</script>
<template>
 <main class="sample-page">
   <header>
     <RouterLink :to="study.user?'/':'/login'" class="icon-btn" aria-label="返回"><ArrowLeft :size="19"/></RouterLink>
     <Brand/><span>问答示例</span>
     <RouterLink :to="study.user?'/':'/login'" class="primary">{{study.user?'返回问答':'登录'}}<ArrowRight :size="16"/></RouterLink>
   </header>
   <Reading :result="sample" example/>
 </main>
</template>
<style scoped>
main{display:flex;flex-direction:column;height:100dvh}
header{display:flex;align-items:center;padding:15px 30px;gap:18px;border-bottom:1px solid var(--line)}
header span:last-of-type{font-size:14px;color:var(--muted)}
.primary{margin-left:auto}
@media(max-width:600px){header{padding:10px;gap:10px}}
</style>
