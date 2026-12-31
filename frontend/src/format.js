import MarkdownIt from 'markdown-it'

// 模型文本仅允许排版。禁止外部链接、图片、原生 HTML 和用户指定的属性。
const markdown = new MarkdownIt({html:false, breaks:true, linkify:false})
  .disable(['autolink','link','image','reference','html_inline','html_block'])
markdown.renderer.rules.text = (tokens, index, options, env) => {
  const plain = markdown.utils.escapeHtml(tokens[index].content)
  return plain.replace(/\[([1-9]\d?)\]/g, (label, number) =>
    env.numbers.has(Number(number))
      ? '<button type="button" class="cite" data-number="'+number+'" aria-label="查看引用 '+number+'">'+label+'</button>'
      : label)
}
export function renderAnswer(text, citations=[]) {
  const numbers = new Set(citations.map(c => c.number))
  return markdown.render(text, {numbers})
}

// 只标记与回答连续相同的文字，始终保留完整原文及原有顺序。
export function sourceParts(content, answer) {
  const size = 6
  const matches = new Set()
  const text = Array.from(answer.replace(/\[\d+\]|[*_`]/g,'').trim())
  for(let i=0;i<=text.length-size;i++) matches.add(text.slice(i,i+size).join(''))
  const parts = []
  // 保留题干用于阅读，但不把疑问句、练习题当作支持结论的原文。
  const sentences = content.match(/[^。！？!?\n]*[。！？!?\n]|[^。！？!?\n]+$/gu) ?? []
  for(const sentence of sentences) {
    const skip = /[?？]$|(?:测试问题|思考题|练习题|例题|习题)\s*[：:]/u.test(sentence)
    const chars = Array.from(sentence)
    let end = 0
    for(let i=0;i<chars.length;i++) {
      if(!skip && i+size<=chars.length && matches.has(chars.slice(i,i+size).join(''))) end = i+size
      const marked = i < end
      if(parts.at(-1)?.marked !== marked) parts.push({marked,text:''})
      parts.at(-1).text += chars[i]
    }
  }
  return parts
}

const stamp = new Intl.DateTimeFormat('zh-CN', {
  year:'numeric',month:'2-digit',day:'2-digit',hour:'2-digit',minute:'2-digit',hourCycle:'h23',
})
export function when(value) {
  return value ? stamp.format(new Date(value)) : ''
}
