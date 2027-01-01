const {state}=require('./store/session')
App({onHide(){this.hidden=true},onShow(){this.hidden=false;const pages=getCurrentPages();const p=pages[pages.length-1];if(state.me&&p&&p.badge)p.badge()}})
