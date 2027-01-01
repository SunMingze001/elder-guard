// 仅为自动化测试模拟 wx 网络、存储及 Page 生命周期，不代替实际渲染器。
const fs=require('node:fs'),assert=require('node:assert/strict')
const pages=require('/app/app.json').pages,api='http://api:8080/api/v1'
const mobile=process.env.MOBILE_TEST==='1'
const checkDemo=process.env.DEMO_CHECK==='1'
function fixture(account){
 if(!/^(elder01|family0[12]|worker0[12]|admin0[12]|outside1)$/.test(account))throw Error('无效测试账号')
 return fs.readFileSync('/run/guard-tests/'+account,'utf8')
}
async function loginSecret(){
 if(['guardqa','guardtest'].includes(process.env.RUN_PROJECT)){
   if(checkDemo)throw Error('隔离测试库使用独立凭据，请在全新演示库验证统一登录')
   return fixture('elder01')
 }
 if(!checkDemo&&process.env.LOGIN_ONLY!=='1')throw Error('全量测试请使用隔离项目')
 // 主项目冒烟验证按需从本地终端读取，不保存用户密码。
 if(!process.stdin.isTTY)return fs.readFileSync(0,'utf8').replace(/[\r\n]+$/,'')
 const rl=require('node:readline/promises').createInterface({input:process.stdin,output:new (require('node:stream').Writable)({write(c,e,cb){cb()}}),terminal:true})
 console.log(checkDemo?'请输入初始化演示密码（不回显）':'请输入 elder01 的当前密码（不回显）')
 try{return await rl.question('')}finally{rl.close()}
}
const storage=new Map()
const trace=new Set()
global.getCurrentPages=()=>[]
global.wx={
 getDeviceInfo(){return {platform:mobile?'ios':'devtools'}},
 getAccountInfoSync(){return {miniProgram:{envVersion:'develop'}}},
 getStorageSync(k){return storage.get(k)||''},setStorageSync(k,v){storage.set(k,v)},removeStorageSync(k){storage.delete(k)},
 navigateTo({url}){wx.lastUrl=url},redirectTo({url}){wx.lastUrl=url},
 async request(c){
  try{
   let uri=mobile?c.url:c.url.replace(/^http:\/\/127\.0\.0\.1:\d+\/api\/v1(?=\/|$)/,api)
   if(c.method==='GET')uri+=(uri.includes('?')?'&':'?')+new URLSearchParams(c.data)
   const r=await fetch(uri,{method:c.method,headers:{...c.header,'Content-Type':'application/json'},body:c.method==='GET'?undefined:JSON.stringify(c.data)})
   if(r.ok)trace.add(c.method+' '+new URL(uri).pathname.replace('/api/v1','').replace(/\/\d+(?=\/|$)/g,'/{id}'))
   c.success({statusCode:r.status,data:await r.json()})
  } catch(e){console.error(e.message);c.fail()}
 },
 reLaunch({url}){wx.lastUrl=url},showToast(){},navigateBack(){}
}
global.getApp=()=>({hidden:false})
const session=require('/app/store/session'),{request}=require('/app/services/http')
const checked=new Set()
async function exercise(name,p,q={}){
 let instance
 global.Page=x=>instance=x
 delete require.cache[require.resolve('/app/pages/'+p)]
 require('/app/pages/'+p)
 instance.setData=function(data){
  for(const [k,v] of Object.entries(data)){
   if(/^(values|labels)\./.test(k))this.data[k.split('.')[0]][k.split('.')[1]]=v
   else this.data[k]=v
  }
 }
 instance.onLoad(q)
 await instance.reload()
 assert(!instance.data.error,p+' '+instance.data.error)
 assert.equal(instance.data.loading,false,p)
 for(const f of instance.data.fields)assert(f.key&&f.label)
 checked.add('pages/'+p)
 if(process.env.SNAPSHOTS==='1'&&!name.startsWith('流程')){
   fs.writeFileSync('/reports/'+p.replace('/','-')+'.json',JSON.stringify(instance.data))
 }
 console.log(name,p,'OK')
 return instance
}
async function main(){
 for(const p of pages)for(const ext of ['.js','.wxml','.wxss','.json'])assert(fs.existsSync('/app/'+p+ext))
 await exercise('guest','auth/register')
 const page=await exercise('guest','auth/login')
 if(mobile){
   const network=require('/app/config/index')
   assert(network.mobile&&network.base&&!network.base.includes('127.0.0.1'))
   const check=network.base+'/preview/check'
   assert.equal((await fetch(check)).status,403)
   await request('GET','/preview/check')
   const host=new URL(network.base).hostname
   assert(!page.data.notice.includes(host))
   const original=wx.request
   wx.request=c=>c.fail({errMsg:'timeout'})
   try {
     await assert.rejects(request('GET','/preview/check'),e=>e.message.includes('无法连接服务')&&!e.message.includes(host))
   } finally { wx.request=original }
   console.log('WLAN 连接、凭证及登录页与错误提示的地址隐藏检查通过')
 }
 wx.showActionSheet=c=>c.success({tapIndex:0})
 wx.showModal=c=>c.success({confirm:true})
 const secret=await loginSecret()
 assert(secret,'需要输入当前密码')
 if(checkDemo){
   // 只在新演示库手动运行。密码由终端输入，不写入快照、示例和测试日志。
   const entries=[
     ['USER','home/index',['elder01','family01','family02','outside1']],
     ['WORKER','worker/tasks',['worker01','worker02']],
     ['ADMIN','admin/home',['admin01','admin02']]
   ]
   for(const [role,home,accounts] of entries)for(const name of accounts){
     wx.lastUrl=''
     for(const [key,value] of [['identifier',name],['password',secret]]){
       page.input({currentTarget:{dataset:{key}},detail:{value}})
     }
     await page.submit()
     assert.equal(session.state.me?.account,name,'演示登录失败 '+name)
     try{
       assert.equal(wx.lastUrl,'/pages/'+home)
       const me=await request('GET','/me')
       assert.equal(me.account,name)
       assert.equal(me.role,role)
       assert.equal(Number(me.mustChange),0)
     }finally{
       await request('POST','/auth/logout')
       session.clear()
     }
     console.log(name,role,'直接登录与退出通过')
   }
   return
 }
 for(const [key,value] of [['identifier',' elder01 '],['password','\u200b'+secret+' ']]){
   page.input({currentTarget:{dataset:{key}},detail:{value}})
 }
 await page.submit()
 assert.equal(session.state.me?.account,'elder01')
 assert.equal((await request('GET','/auth/session')).account,'elder01')
 await request('POST','/auth/logout')
 session.clear()
 console.log('登录页输入、粘贴清理、提交与退出通过')
 if(process.env.LOGIN_ONLY==='1')return
 if(process.env.FLOW_TEST==='1'){
  assert(!mobile&&process.env.QA_ONLY==='yes'&&process.env.RUN_PROJECT==='guardqa','只允许使用隔离环境')
  await require('/flow.cjs')({exercise,session,request,trace,fixture})
 }
 for(const name of ['elder01','worker01','admin01']){
  session.save(await request('POST','/auth/login',{identifier:name,password:fixture(name)}))
  session.state.elder=(await request('GET','/elders')).items.find(e=>e.id==='1')
  for(const p of pages){
   let k=p.slice(6)
   if(k.startsWith('auth/'))continue
   const allowed=name==='admin01'?['admin/']:name==='worker01'?['worker/']:['care/','mine/','elder/','home/','alert/']
   if(!allowed.some(prefix=>k.startsWith(prefix)))continue
   await exercise(name,k,['admin/dispatch','elder/detail','elder/edit','alert/detail','alert/handle'].includes(k)?{id:'1'}:{})
  }
  await request('POST','/auth/logout')
  session.clear()
 }
 assert.equal(checked.size,pages.length)
 console.log(checked.size+' 个页面脚本及初始化通过')
}
main().catch(e=>{console.error(e);process.exitCode=1})
