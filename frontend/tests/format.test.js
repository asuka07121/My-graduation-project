import { test } from 'node:test'
import assert from 'node:assert/strict'
import { renderAnswer, sourceParts, sourceExcerpt } from '../src/format.js'

test('按引用编号映射重复、不连续的编号', () => {
  const html=renderAnswer('说明 [2] 另一个 [5] 还是 [2] 未提供 [1]',[{number:2},{number:5}])
  assert.deepEqual([...html.matchAll(/data-number="(\d+)"/g)].map(hit=>hit[1]),['2','5','2'])
  assert.match(html,/未提供 \[1\]/)
})

test('普通回答、代码和无引用回答的方括号保持原样', () => {
  assert.doesNotMatch(renderAnswer('array[2]'),/<button/)
  assert.doesNotMatch(renderAnswer('`array[2]`',[{number:2}]),/<button/)
  assert.doesNotMatch(renderAnswer('当前资料不足以回答这个问题。',[]),/<button/)
})

test('模型返回值只能生成安全排版，不能注入 HTML、加载图片或触发外链',()=>{
  const answer='**测试** <img src=x onerror=alert(1)>\n\n![图](https://example.org/a.png)\n\n[外链](https://example.org)'
  const html=renderAnswer(answer)
  assert.match(html,/<strong>测试<\/strong>/)
  assert.doesNotMatch(html,/<img|<a\s|<script|<iframe/i)
})

test('高亮答案而不标记重复题干，保持完整的历史原文',()=>{
  const fact='死锁的四个必要条件是互斥、请求并保持、不可剥夺和循环等待。'
  const content='📖 三、死锁 产生'+fact+'  测试问题：死锁的四个必要条件是什么？\n练习题：死锁的四个必要条件'
  const parts=sourceParts(content,fact+'[2]')
  assert.equal(parts.map(p=>p.text).join(''),content)
  assert.deepEqual(parts.filter(p=>p.marked).map(p=>p.text),[fact])
  assert.ok(!sourceParts('死锁的四个必要条件是什么?',fact).some(p=>p.marked))
})

test('文字标记保留原文和空白，合并重叠的相同文字',()=>{
  const text='第一句。\n死锁的四个必要条件是互斥、请求并保持。 之后还有其他条件。'
  const parts=sourceParts(text,'**死锁的四个必要条件**是互斥、请求并保持。 [2]')
  assert.equal(parts.map(p=>p.text).join(''),text)
  assert.deepEqual(parts.filter(p=>p.marked).map(p=>p.text),['死锁的四个必要条件是互斥、请求并保持。'])
  assert.deepEqual(sourceParts('没有依据','无匹配的答案'),[{text:'没有依据',marked:false}])
})

test('引用预览保留原句上下文，不把下一句的开头拼进来', () => {
  const text = '条件是什么？产生死锁的必要条件包括互斥。预防死锁可以破坏其中一个条件。'
  assert.equal(sourceExcerpt(text, '死锁的必要条件包括互斥。预防死锁可以从这里开始。 [2]'), '产生死锁的必要条件包括互斥。')
  assert.equal(sourceExcerpt('\n原文第一句。后文。', '没有连续相同文本'), '原文第一句。')
  assert.equal(sourceExcerpt('', '回答'), '')
})
