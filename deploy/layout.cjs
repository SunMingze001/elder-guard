// 离线排版检查。仅映射本项目使用的 WXML 子集，不能替代微信原生渲染与系统授权测试。
const fs=require('node:fs'),assert=require('node:assert/strict')
const {parseDocument}=require('htmlparser2')
const puppeteer=require('puppeteer-core')
const read=p=>fs.readFileSync('/app/'+p,'utf8')
const pages=JSON.parse(read('app.json')).pages
const css=read('app.wxss').replace(/^page/,'body')+read('styles/page.wxss')
const tree=parseDocument(read('components/screen.wxml'),{xmlMode:true,decodeEntities:false})
const expressions=new Map(),icons=new Map()
function expr(s,o){
  const code=s.slice(2,-2)
  if(!expressions.has(code)) expressions.set(code,new Function('d','with(d){return ('+code+')}'))
  // 仅编译项目模板表达式，绝不将接口文本拼入表达式。
  return expressions.get(code)(new Proxy(o,{has:()=>true}))
}
const esc=v=>String(v??'').replaceAll('&','&amp;').replaceAll('<','&lt;').replaceAll('"','&quot;')
const fill=(v,o)=>v.replace(/\{\{.*?\}\}/g,x=>expr(x,o)??'')
function render(nodes,o){
  let html='',matched=false
  for(const n of nodes){
    if(n.type==='text'){
      if(n.data.trim()) html+=esc(fill(n.data,o))
      continue
    }
    if(n.type!=='tag')continue
    const a=n.attribs
    if(a['wx:if']){matched=!!expr(a['wx:if'],o);if(!matched)continue}
    if(a['wx:elif']){if(matched)continue;matched=!!expr(a['wx:elif'],o);if(!matched)continue}
    if('wx:else' in a&&matched)continue
    const items=a['wx:for']?expr(a['wx:for'],o):[null]
    items.forEach((item,index)=>{
      const ctx=a['wx:for']?{...o,index,[a['wx:for-item']||'item']:item}:o
      const tag=({view:'div',picker:'div',text:'span',image:'img'})[n.name]||n.name
      if(tag==='block'){html+=render(n.children,ctx);return}
      html+='<'+tag+' class="'+esc(fill(a.class||'',ctx))+'"'
      if(tag==='img'){
        const src=fill(a.src,ctx)
        assert(/^\/components\/icons\/[a-z-]+\.svg$/.test(src),src)
        if(!icons.has(src))icons.set(src,Buffer.from(read(src)).toString('base64'))
        html+=' src="data:image/svg+xml;base64,'+icons.get(src)+'">'
      }else if(tag==='input')html+='>'
      else html+='>'+render(n.children,ctx)+'</'+tag+'>'
    })
  }
  return html
}
async function test(){
  const browser=await puppeteer.launch({executablePath:'/usr/bin/chromium',args:['--no-sandbox','--disable-dev-shm-usage']})
  const errors=[],checks=[]
  try {
    const page=await browser.newPage()
    for(const width of [320,375,430,768]){
      const height=width===320?568:width===768?1024:812
      await page.setViewport({width,height})
      for(const large of [false,true])for(const path of pages){
        const name=path.slice(6).replace('/','-')
        const data=JSON.parse(fs.readFileSync('/reports/'+name+'.json'))
        assert.equal(data.path,path.slice(6))
        assert(!data.error)
        assert(read(path+'.wxml').includes('components/screen.wxml'))
        assert(read(path+'.wxss').includes('styles/page.wxss'))
        const html=render(tree.children,{...data,large,unread:123})
        await page.setContent('<!doctype html><meta charset=utf-8><style>body{margin:0}button{border:0}input,textarea{font:inherit}'+css+'</style>'+html)
        const result=await page.evaluate(()=>{
          let bad=[]
          const all=s=>Array.from(document.querySelectorAll(s))
          if(document.documentElement.scrollWidth>innerWidth+1)bad.push('页面横向溢出')
          for(const el of all('button,.selector,.control,.badge,.title,.card,.headline,.grid,.big,.brand-icon,img')){
            const r=el.getBoundingClientRect()
            if(!r.width)continue
            if(r.left<-.5||r.right>innerWidth+.5||el.scrollWidth>el.clientWidth+1)bad.push('宽度 '+el.className)
            if(el.matches('button,.selector,.control')&&r.height<48)bad.push('点击高度 '+el.className)
            if(el.matches('img')&&!el.naturalWidth)bad.push('图标 '+el.className)
            if(el.matches('.big')&&r.height>parseFloat(getComputedStyle(el).lineHeight)+2)bad.push('求助换行')
          }
          const grid=all('.tile')
          if(grid.length>=4&&innerWidth<600&&grid[0].offsetTop!==grid[1].offsetTop)bad.push('首行未对齐')
          const nav=document.querySelector('.tabs')
          if(nav){
            const last=nav.previousElementSibling
            if(last&&last.getBoundingClientRect().bottom-Math.max(0,document.documentElement.scrollHeight-innerHeight)>nav.getBoundingClientRect().top+1)bad.push('底部遮挡')
          }
          return {bad:[...new Set(bad)],controls:all('button,.selector,.control').length}
        })
        if(result.bad.length)errors.push({name,width,large,...result})
        checks.push({name,width,large,...result})
        if((width===375&&!large||width===320&&large)&&['home-index','admin-home','worker-tasks','auth-login','care-health','mine-messages','admin-settings'].includes(name))
          await page.screenshot({path:'/reports/'+name+'-'+width+'.png'})
      }
    }
  }finally{await browser.close()}
  fs.writeFileSync('/reports/layout-results.json',JSON.stringify(checks,null,2))
  console.log(checks.length+' 组布局，'+checks.reduce((s,r)=>s+r.controls,0)+' 个控件，异常 '+errors.length)
  if(errors.length){console.log(errors.slice(0,8));process.exitCode=1}
}
test().catch(e=>{console.error(e);process.exitCode=1})
