from pathlib import Path

from reportlab.pdfbase import pdfmetrics
from reportlab.pdfbase.ttfonts import TTFont
from reportlab.lib import colors
from reportlab.lib.styles import ParagraphStyle
from reportlab.lib.pagesizes import A4
from reportlab.platypus import SimpleDocTemplate, Paragraph, Spacer
from pypdf import PdfReader

root = Path(__file__).resolve().parents[1]
output = root / 'output' / 'pdf' / 'os-study-notes.pdf'
output.parent.mkdir(parents=True, exist_ok=True)
pdfmetrics.registerFont(TTFont('Chinese', 'C:/Windows/Fonts/simsun.ttc', subfontIndex=0))
title = ParagraphStyle('title', fontName='Chinese', fontSize=23, leading=32,
                       textColor=colors.HexColor('#18334f'), spaceAfter=16)
heading = ParagraphStyle('heading', fontName='Chinese', fontSize=14, leading=22,
                         textColor=colors.HexColor('#18334f'), spaceBefore=16, spaceAfter=8)
body = ParagraphStyle('body', fontName='Chinese', fontSize=11, leading=20, wordWrap='CJK', spaceAfter=8)
story = [Paragraph('操作系统学习笔记', title),
         Paragraph('408 智能学习问答系统 · 上传与检索测试资料', body),
         Paragraph('原创简化学习材料，供接口测试使用；不是官方教材或考试标准答案。', body)]
sections = [
    ('一、进程与线程',
     '进程是资源分配的基本单位，线程是处理器调度的基本单位。同一进程内的线程共享地址空间等资源，但每个线程有自己的栈和寄存器上下文。',
     '测试问题：同一进程内的线程共享哪些资源？'),
    ('二、进程的基本状态',
     '进程的三个基本状态是就绪、运行和阻塞。就绪表示除处理器外，运行所需条件已经具备；运行表示正在处理器上执行；阻塞表示等待某个事件，例如输入输出完成。阻塞进程在等待事件发生后通常先进入就绪状态。',
     '测试问题：输入输出完成后，阻塞进程通常进入什么状态？'),
    ('三、死锁的必要条件',
     '产生死锁的四个必要条件是互斥、请求并保持、不可剥夺和循环等待。预防死锁可以通过破坏其中至少一个必要条件实现。四个条件同时具备，并不意味着系统必然已经发生死锁。',
     '测试问题：死锁的四个必要条件是什么？'),
    ('四、分页与缺页',
     '分页存储管理将虚拟地址空间划分为页，将物理内存划分为与页等大的页框。页表记录虚拟页与物理页框的映射。在请求分页系统中，访问的页面尚未装入内存时，会触发缺页异常，由操作系统处理。',
     '测试问题：访问尚未装入内存的页面时，会触发什么？')
]
for name, text, question in sections:
    story.extend([Paragraph(name, heading), Paragraph(text, body), Paragraph(question, body)])

def footer(canvas, doc):
    canvas.setFont('Chinese', 9)
    canvas.setFillColor(colors.HexColor('#64748b'))
    canvas.drawString(48, 30, 'learning-qa | 测试资料 | 科目代码 OS')
    canvas.drawRightString(A4[0] - 48, 30, str(doc.page))

SimpleDocTemplate(str(output), pagesize=A4, leftMargin=48, rightMargin=48,
                  topMargin=42, bottomMargin=48,
                  title='操作系统学习笔记', author='learning-qa').build(
                      story, onFirstPage=footer, onLaterPages=footer)
reader = PdfReader(str(output))
text = '\n'.join(page.extract_text() for page in reader.pages)
assert len(reader.pages) == 1
assert all(term in text for term in ['进程', '线程', '死锁', '缺页'])
assert output.read_bytes().startswith(b'%PDF-')
print(f'PDF verified: {len(reader.pages)} page, {output.stat().st_size} bytes; Chinese text extractable')
print(output)
