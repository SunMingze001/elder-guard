// 在隔离项目内操作实际 Page 事件。使用新档案，不使用手机拨号或外部通知。
const assert=require('node:assert/strict')
const crypto=require('node:crypto')
module.exports=async({exercise,session,request,trace,fixture})=>{
  const pwd='A1'+crypto.randomBytes(16).toString('hex')
  const staffPassword='A1'+crypto.randomBytes(16).toString('hex')
  const account='qa'+crypto.randomBytes(5).toString('hex'),mobile='17'+crypto.randomInt(100000000,999999999)
  let problem='',temporary='',key=''
  wx.showModal=c=>{
    if(c.title.includes('临时密码'))temporary=c.content
    if(c.title.includes('凭证'))key=c.content
    if(/未完成|错误|失败/.test(c.title))problem=c.content
    c.success({confirm:true})
  }
  const page=(p,id)=>exercise('流程',p,id?{id:String(id)}:{})
  const read=p=>request('GET',p)
  const check=p=>{assert.equal(problem,'');assert(!p.data.error,p.data.error)}
  async function fill(p,values){
    assert(p.submitFn,p.data.path+' 未显示表单')
    for(const [key,value] of Object.entries(values)){
      const field=p.data.fields.find(f=>f.key===key)
      assert(field,p.data.path+' 缺少 '+key)
      const e={currentTarget:{dataset:{key}},detail:{value}}
      if(field.options){
        e.detail.value=field.options.findIndex(o=>String(o.value)===String(value))
        assert(e.detail.value>=0,'选项不存在 '+key)
        p.pick(e)
      }else p.input(e)
    }
    await p.submit()
    check(p)
  }
  async function click(p,label,which=()=>true){
    const controls=[...p.data.tiles,...p.data.buttons,...p.data.cards.filter(which).flatMap(c=>c.actions)]
    const a=controls.find(b=>b.label===label)
    assert(a,'找不到 '+label+' '+p.data.path)
    await p.act({currentTarget:{dataset:{id:a.id}}})
    check(p)
  }
  async function login(identifier){
    if(session.state.me)await click(await page('mine/index'),'退出登录')
    await fill(await page('auth/login'),{identifier,password:[account,mobile].includes(identifier)?pwd:identifier==='w'+account?staffPassword:fixture(identifier)})
    assert(session.state.me)
  }
  await fill(await page('auth/register'),{account,nickname:'测试亲属',mobile,password:pwd,again:pwd})
  await assert.rejects(request('POST','/auth/register',{account,nickname:'重名测试',mobile,password:pwd}),x=>x.status===409)
  await login(mobile)
  const contact={fullName:'联调老人',birthDate:'1953-05-21',address:'测试社区一号楼',healthStatus:'日常可自理',c0:'测试子女',m0:mobile,r0:'子女'}
  await fill(await page('elder/edit'),contact)
  const e=(await read('/elders')).items[0].id
  await fill(await page('elder/edit',e),{address:'示范社区 02 栋'})
  const draft=await page('elder/detail',e)
  assert(!draft.data.buttons.some(b=>b.label==='家属关系'))
  await click(draft,'提交审核')
  const review=async(decision)=>{
    const rows=await read('/admin/revisions?status=PENDING')
    const r=rows.items.find(x=>x.elderId===e)
    await fill(await page('admin/reviews',r.id),{decision,reason:'核对详细住址'})
  }
  await login('admin01');await review('REJECTED')
  await login(account)
  assert.equal((await read('/elders/'+e)).status,'REJECTED')
  await fill(await page('elder/edit',e),{address:'示范社区 02 栋 301'})
  await click(await page('elder/detail',e),'提交审核')
  await login('admin01');await review('APPROVED')
  await fill(await page('elder/links',e),{workerId:'3'})
  await login(account)
  await fill(await page('elder/links',e),{account:'family02'})
  await login('family02')
  await click(await page('elder/links'),'接受',c=>c.title.includes('测试亲属'))
  await login(account)
  const home=await page('home/index')
  // 让服务器真实建单，只丢弃客户端第一次回执。第二次操作只应查回同一单。
  const original=wx.request
  let created
  wx.request=c=>{
    if(!c.url.endsWith('/alerts/sos'))return original(c)
    return original({...c,success:r=>{created=r.data.data.id;c.fail({errMsg:'timeout'})}})
  }
  await home.help()
  assert(problem.includes('尚未确认求助送达'))
  problem=''
  assert(home.data.pending)
  wx.request=original
  await home.help();check(home)
  assert(!home.data.pending)
  const id=wx.lastUrl.split('id=')[1]
  assert(id)
  assert.equal(id,created)
  assert.equal((await read('/alerts?elderId='+e)).items.length,1)
  const detail=()=>read('/alerts/'+id)
  assert.equal((await detail()).elderId,e)
  await login('worker01')
  assert((await read('/messages')).items.some(m=>m.bizId===id&&m.bizType==='ALERT'))
  const inbox=await page('mine/messages')
  await click(inbox,'未读')
  await click(inbox,'本页已读')
  await click(await page('alert/detail',id),'立即接单')
  await fill(await page('alert/handle',id),{type:'progress',note:'已电话联系'})
  const handle=await page('alert/handle',id)
  handle.input({currentTarget:{dataset:{key:'note'}},detail:{value:'上门核实安全'}})
  handle.pick({currentTarget:{dataset:{key:'type'}},detail:{value:2}})
  const png=Buffer.from('iVBORw0KGgoAAAANSUhEUgAAAAEAAAABCAQAAAC1HAwCAAAAC0lEQVR42mNk+A8AAQUBAScY42YAAAAASUVORK5CYII=','base64')
  wx.chooseMedia=o=>o.success({tempFiles:[{tempFilePath:'qa.png',size:png.length}]})
  wx.uploadFile=async o=>{
    const form=new FormData()
    form.append(o.name,new Blob([png],{type:'image/png'}),o.filePath)
    try{
      const url=o.url.replace(/^http:\/\/127\.0\.0\.1:\d+\/api\/v1(?=\/|$)/,'http://api:8080/api/v1')
      const r=await fetch(url,{method:'POST',headers:o.header,body:form})
      o.success({statusCode:r.status,data:await r.text()})
    }catch(e){o.fail(e)}
  }
  await handle.act({currentTarget:{dataset:{id:handle.data.photoAction.id}}})
  handle.onHide();handle.onShow();handle.onHide()
  assert.equal(handle.data.values.note,'上门核实安全')
  await fill(handle,{type:'resolve',outcome:'NORMAL'})
  await login('admin01')
  assert.deepEqual((await page('alert/detail',id)).data.fields[0].options.map(x=>x.value),['RETURN'])
  await login('family02')
  assert((await read('/messages')).items.some(m=>m.bizId===id&&m.bizType==='ALERT'))
  const feedback=await page('alert/detail',id)
  const cache=new Map()
  wx.env={USER_DATA_PATH:'test'}
  wx.getFileSystemManager=()=>({
    writeFileSync:(key,data,encoding)=>cache.set(key,Buffer.from(data,encoding)),
    unlink:({filePath})=>cache.delete(filePath)
  })
  let previewed=false
  wx.previewImage=({urls})=>{previewed=cache.get(urls[0])?.readUInt16BE(0)===0xffd8}
  await click(feedback,'查看照片')
  assert(previewed)
  await fill(feedback,{decision:'CONFIRM',rating:'5',comment:'确认已解决'})
  assert.equal(feedback.data.fields.length,0)
  feedback.onUnload()
  assert.equal(cache.size,0)
  await login('admin01')
  await fill(await page('alert/detail',id),{decision:'CLOSE',reason:'完成回访'})
  assert.equal((await detail()).status,'CLOSED')
  const stats=await page('admin/stats')
  for(const k of ['近六月','超时率','处置率','健康异常率','排除模拟','告警数','包含模拟','近七日','告警明细'])await click(stats,k)
  const query=Object.fromEntries(new URLSearchParams(wx.lastUrl.split('?')[1]))
  const items=await exercise('流程','admin/alerts',query)
  assert(items.data.cards.length)
  const settings=await page('admin/settings')
  const version=(await read('/admin/rules')).revisionNo
  await fill(settings,{reason:'隔离环境核对规则发布'})
  assert.equal(+(await read('/admin/rules')).revisionNo,+version+1)
  await page('admin/archive')
  await login(account)
  await page('home/index')
  const checkin=await page('care/checkin')
  await fill(checkin,{note:'今日平安'})
  assert.equal(checkin.data.fields.length,0)
  assert.equal(checkin.data.notice,'今天已报平安')
  await fill(await page('care/plan'),{drugName:'演示品',doseText:'遵医嘱',localTime:'22:00'})
  const meds=await page('care/medicine')
  await click(meds,'查看计划')
  assert(meds.data.cards.some(c=>c.title.includes('演示品')))
  const dose=(await read('/elders/'+e+'/doses')).items.find(t=>t.drugName==='演示品')
  if(dose){
    const fromMsg=await exercise('流程','care/medicine',{task:dose.id})
    assert.equal(fromMsg.data.cards.length,1)
    assert(fromMsg.data.cards[0].title.includes('演示品'))
  }
  await click(meds,'停用')
  assert(meds.data.cards[0].lines.includes('已停用'))
  await fill(await page('mine/profile'),{currentPassword:pwd,nickname:'家属联调'})
  assert.equal(session.state.me.nickname,'家属联调')
  const health=await page('care/health')
  health.input({currentTarget:{dataset:{key:'valueAux'}},detail:{value:'80'}})
  health.pick({currentTarget:{dataset:{key:'metric'}},detail:{value:1}})
  assert.equal(health.data.values.valueAux,'')
  for(const [metric,valueMain] of [['BP','120'],['TEMP','36.8'],['GLUCOSE','5.5']]){
    await fill(await page('care/health'),{metric,valueMain,...(metric==='BP'?{valueAux:'80'}:{})})
  }
  const trend=await page('care/trend')
  await click(trend,'体温');await click(trend,'30 天')
  assert(trend.data.chart.includes('体温'))
  await fill(await page('mine/settings'),{largeText:1})
  assert((await page('mine/index')).data.large)
  await login('worker01')
  await fill(await page('worker/visits',e),{at:'11:10'})
  let visit=await page('worker/visits',e)
  await click(visit,'签到')
  await fill(visit,{conclusion:'访视中发现异常',abnormal:1})
  assert((await read('/visits?elderId='+e)).items[0].alertId)
  await login('admin01')
  const devices=await page('admin/devices')
  const serial='DEV'+account
  await fill(devices,{serial,elderId:e,name:'隔离设备'})
  assert(key)
  const target=c=>c.title.includes(serial)
  await click(devices,'停用',target)
  await click(devices,'启用',target)
  const oldKey=key
  await click(devices,'轮换密钥',target)
  assert(key!==oldKey)
  await click(devices,'模拟跌倒',target)
  await click(devices,'设备联调')
  await fill(devices,{serial,deviceKey:key,eventType:'ABNORMAL'})
  assert.equal(devices.data.values.deviceKey,'')
  const aid=wx.lastUrl.split('id=')[1]
  const unit=await page('alert/detail',aid)
  await fill(unit,{level:'L1',reason:'演练升级'})
  await fill(await page('admin/dispatch',aid),{candidateId:'3',reason:'专人跟进'})
  await login('worker01')
  await click(await page('alert/detail',aid),'立即接单')
  await fill(await page('alert/handle',aid),{type:'transfer-requests',note:'申请转派'})
  await login('admin01')
  await click(await page('alert/detail',aid),'驳回转派')
  const staff='w'+account
  const users=await page('admin/users')
  await click(users,'创建人员')
  await fill(users,{role:'WORKER',mobile:'18'+mobile.slice(2),account:staff,nickname:'隔离网格员'})
  assert(temporary)
  await click(users,'查找账号')
  await fill(users,{keyword:staff})
  await click(users,'停用')
  await click(users,'启用')
  await click(await page('mine/index'),'退出登录')
  await fill(await page('auth/login'),{identifier:staff,password:temporary})
  assert(session.state.me.mustChange)
  await fill(await page('mine/password'),{oldPassword:temporary,newPassword:staffPassword,again:staffPassword})
  assert.equal(session.state.me,null)
  await login(staff)
  assert(!session.state.me.mustChange)
  await click(await page('mine/index'),'退出登录')
  console.log('设备联调、轮换、启停、派单、转派申请、驳回、规则发布、消息、人员管理和首次改密通过')
  console.log('页面事件闭环通过：注册、退回重审、分配、家属、SOS、接单、处置、反馈、归档、统计、打卡、用药、三项指标、大字、探访')
}
