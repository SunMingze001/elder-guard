// 只转发到固定的 Compose API。预览凭证仅对本次启动有效，不能代替业务登录。
const fs = require('node:fs')
const http = require('node:http')
const {isIPv4} = require('node:net')
const {randomBytes} = require('node:crypto')
const ip = process.env.PREVIEW_IP
const port = process.env.PREVIEW_PORT
const file = '/local/preview.js'
const write = obj => {
  // 先写完再替换，避免开发者工具在编译时读到空文件。
  const tmp = file + '.tmp'
  fs.writeFileSync(tmp, 'module.exports = ' + JSON.stringify(obj) + ';\n')
  fs.renameSync(tmp, file)
}
if (process.argv.includes('--clear')) {
  write({})
  process.exit(0)
}
if (!isIPv4(ip) || !/^(10\.|192\.168\.|172\.(1[6-9]|2\d|3[01])\.)/.test(ip))
  throw Error('请指定电脑当前 Wi-Fi 的内网 IPv4 地址')
const key = randomBytes(24).toString('hex')
const base = 'http://' + ip + ':' + port + '/api/v1'
const ttl = 8 * 60 * 60 * 1000
function reply(res, status, message) {
  if (res.headersSent) return res.destroy()
  res.writeHead(status, {'Content-Type':'application/json; charset=utf-8','Cache-Control':'no-store'})
  res.end(JSON.stringify({code:status===200?0:status*100+1,message,data:null}))
}
const server = http.createServer(async (req,res)=>{
  if (req.url==='/ping' && req.method==='GET') {
    try {
      // 仅检查 API 的监听端口，不制造登录失败、审计或消息记录。
      await new Promise((resolve,reject)=>{
        const socket=require('node:net').connect(8080,'api')
        socket.setTimeout(3000,()=>socket.destroy(Error('timeout')))
        socket.once('error',reject)
        socket.once('connect',()=>{socket.destroy();resolve()})
      })
      return reply(res,200,'安家守护：手机预览网络正常')
    } catch {}
    return reply(res,503,'后端未就绪')
  }
  if (!req.url.startsWith('/api/v1/') || !['POST','GET','PUT','DELETE'].includes(req.method))
    return reply(res,404,'路径不可用')
  if (req.headers['x-guard-preview']!==key)
    return reply(res,403,'预览码已更新，请重新编译并扫码')
  if (req.url==='/api/v1/preview/check' && req.method==='GET') {
    try {
      const response=await fetch('http://127.0.0.1:8086/ping',{signal:AbortSignal.timeout(4000)})
      if(response.ok) return reply(res,200,'连接正常')
    } catch {}
    return reply(res,503,'后端尚未就绪')
  }
  const headers={}
  for (const k of ['content-type','content-length','authorization','x-device-serial','x-device-key'])
    if(req.headers[k]!==undefined) headers[k]=req.headers[k]
  const upstream = http.request({host:'api',port:8080,method:req.method,path:req.url,headers}, r=>{
    res.writeHead(r.statusCode,r.headers)
    r.pipe(res)
  })
  upstream.setTimeout(15000,()=>upstream.destroy())
  upstream.on('error',()=>reply(res,502,'后端暂时不可用，请检查容器状态'))
  req.on('aborted',()=>upstream.destroy())
  req.pipe(upstream)
})
server.listen(8086,'0.0.0.0',()=>{
  write({base,key})
  console.log('手机预览已开启（8 小时）')
})
function close(){
  write({})
  server.close()
  server.closeAllConnections()
  process.exit(0)
}
process.on('SIGTERM',close)
process.on('SIGINT',close)
setTimeout(close,ttl)
