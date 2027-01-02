const {chromium}=require('C:/Users/Administrator/.cache/codex-runtimes/codex-primary-runtime/dependencies/node/node_modules/playwright');
(async()=>{
  const browser=await chromium.launch({headless:true,executablePath:'C:/Program Files (x86)/Google/Chrome/Application/chrome.exe'});
  try{
    const page=await browser.newPage({viewport:{width:850,height:800}}),errors=[];
    page.on('pageerror',error=>errors.push(error.message));
    await page.goto('file:///E:/AAA%20Happytrain/code/new/out/wanghun-runtime/stage-preview-check.html');
    await page.waitForTimeout(1200);
    const frame=page.frames().find(f=>f!==page.mainFrame());
    if(!frame)throw Error('No preview frame');
    await frame.locator('#wh-stage').selectOption('trial');
    await frame.locator('[data-action="open"][data-design="iron"]').click();
    await page.waitForTimeout(350);
    await page.screenshot({path:'out/wanghun-runtime/stage-preview-checked.png',fullPage:true});
    for(const scheme of ['iron','rift','seals']){
      await frame.evaluate(s=>{
        document.querySelectorAll('[data-variant]').forEach(e=>e.hidden=e.querySelector('canvas').dataset.design!==s);
      },scheme);
      for(const action of ['open','win','fail']){
        await frame.locator('[data-action="'+action+'"][data-design="'+scheme+'"]').click();
        await page.waitForTimeout(100);
      }
    }
    await page.setViewportSize({width:340,height:800});
    await page.waitForTimeout(100);
    const overflow=await frame.evaluate(()=>document.documentElement.scrollWidth>document.documentElement.clientWidth+1);
    if(errors.length||overflow)throw Error(JSON.stringify({errors,overflow}));
    console.log('STAGE_PREVIEW_PASS three schemes, opening and both endings, narrow viewport');
  }finally{await browser.close()}
})().catch(error=>{console.error(error);process.exitCode=1});
