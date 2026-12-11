#!/usr/bin/env bash
# Verify the actual bundled camera helper against DOM fixtures (requires Node.js).
set -euo pipefail
root="$(cd -- "$(dirname -- "${BASH_SOURCE[0]}")/.." && pwd)"
classes=$(mktemp -d)
trap 'rm -rf -- "$classes"' EXIT
cat > "$classes/LensHelperDump.java" <<'JAVA'
package io.github.l0stbyte001.screenscope;
final class LensHelperDump {
    public static void main(String[] args) {
        System.out.print(args.length==0?LensWebFlow.OPEN_CAMERA_PANEL:args[0].equals("upload")?LensWebFlow.CROP_UPLOAD_SCRIPT:args[0].equals("dismiss")?LensWebFlow.DISMISS_AUTO_LENS_PANEL:args[0].equals("all")?LensWebFlow.SELECT_ALL_RESULTS:args[0].equals("links")?LensWebFlow.RESULT_LINK_AT_POINT:LensWebFlow.SUBMIT_STAGED_CROP);
    }
}
JAVA
cache="${GRADLE_USER_HOME:-$HOME/.gradle}/caches/modules-2/files-2.1/com.google.zxing/core/3.5.4"
jar=${1:-$(find "$cache" -name 'core-3.5.4.jar' -print -quit)}
test -f "$jar"
base="$root/app/src/main/java/io/github/l0stbyte001/screenscope"
javac -cp "$jar" -d "$classes" "$base/LensWebFlow.java" "$base/QrPayload.java" "$classes/LensHelperDump.java"
java -cp "$classes" io.github.l0stbyte001.screenscope.LensHelperDump > "$classes/lens.js"
java -cp "$classes" io.github.l0stbyte001.screenscope.LensHelperDump upload > "$classes/upload.js"
java -cp "$classes" io.github.l0stbyte001.screenscope.LensHelperDump submit > "$classes/submit.js"
java -cp "$classes" io.github.l0stbyte001.screenscope.LensHelperDump dismiss > "$classes/dismiss.js"
java -cp "$classes" io.github.l0stbyte001.screenscope.LensHelperDump all > "$classes/all.js"
java -cp "$classes" io.github.l0stbyte001.screenscope.LensHelperDump links > "$classes/links.js"
node - "$classes/lens.js" "$classes/upload.js" "$classes/submit.js" "$classes/dismiss.js" "$classes/all.js" "$classes/links.js" <<'JS'
const assert = require('node:assert/strict');
const fs = require('node:fs');
const vm = require('node:vm');
const helper = fs.readFileSync(process.argv[2], 'utf8');

function fixture({ overlay = false, alreadyOpen = false, accessibilityLabel = 'Search by image', jsname = '', path = '/imghp', origin = 'https://www.google.com' } = {}) {
    let cameraClicks = 0, fileClicks = 0;
    const rect = left => ({left,top:25,width:20,height:20});
    const camera = {
        getAttribute:name => name === 'aria-label' ? accessibilityLabel : name === 'jsname' ? jsname : name === 'role' ? 'button' : '',
        getBoundingClientRect:()=>rect(10),
        click:()=>cameraClicks++
    };
    const upload = {
        getAttribute:()=>null,
        textContent:'upload a file',
        getBoundingClientRect:()=>alreadyOpen?rect(55):({width:0,height:0}),
        click:()=>fileClicks++
    };
    const context = {
        window:{},
        location:{origin,pathname:path},
        document:{
            querySelectorAll:()=>[camera,upload],
            elementFromPoint:x=>overlay?null:(x<40?camera:upload)
        },
        innerWidth:200,innerHeight:100,setTimeout:fn=>fn()
    };
    vm.runInNewContext(helper,context);
    vm.runInNewContext(helper,context);
    assert.equal(fileClicks,0,'must never click the upload control');
    return cameraClicks;
}
assert.equal(fixture(),1);
assert.equal(fixture({path:'/'}),1,'direct landing path can open the form');
assert.equal(fixture({accessibilityLabel:'',jsname:'R5mgy'}),1,'verified camera markup fallback');
assert.equal(fixture({accessibilityLabel:'Upload a file'}),0,'never actuate a control named Upload a file');
assert.equal(fixture({overlay:true}),0,'must not click through a consent screen');
assert.equal(fixture({alreadyOpen:true}),0,'must leave an open upload panel intact');
assert.equal(fixture({path:'/search'}),0,'results page left alone');
assert.equal(fixture({origin:'https://consent.google.com'}),0,'consent page left alone');
const uploadHelper = fs.readFileSync(process.argv[3], 'utf8');
const submitHelper=fs.readFileSync(process.argv[4],'utf8');
function cropFixture({origin='https://www.google.com', pathname='/', obscured=false, known=true,
                       token=false, preview=false, thumbnail=false, search=true, busy=false,
                       query='', removedForm=false, focusable=true, modal=false, otherModal=false, ai=false, replacement=false, noEditor=false}={}) {
    const pastes=[];
    let clicks=0, closes=0, covered=false, pasted=false;
    const rect=left=>({left,top:25,width:20,height:20});
    const attrs=(left)=>({closest:()=>null,getClientRects:()=>[rect(left)],getBoundingClientRect:()=>rect(left)});
    const remove={...attrs(40),getAttribute:name=>name==='aria-label'?'Remove image':null};
    const button={
        ...attrs(70),name:'btnK',textContent:'Search',getAttribute:()=>null,click:()=>clicks++
    };
    const close={...attrs(160),click:()=>{closes++;covered=false;}};
    const header={...attrs(165),getClientRects:()=>covered?[rect(165)]:[],
        textContent:otherModal?'Consent':'Search any image with Google Lens'};
    const modalNode={querySelector:s=>s==='h1'?header:close};
    const aiButton={...attrs(185),textContent:'AI Mode',getAttribute:()=>null};
    const image={...attrs(100),src:'blob:https://www.google.com/crop',complete:true,naturalWidth:300};
    const progress=attrs(130);
    const box={};
    const searchField={
        ...attrs(10),value:query,
        closest:selector=>known && selector.includes('paste:')?box:null,
        focus:()=>{if(focusable) doc.activeElement=searchField;},
        dispatchEvent:event=>{pastes.push(event);pasted=true;}
    };
    const newEditor={...searchField,closest:()=>null,focus:()=>{if(focusable) doc.activeElement=newEditor;}};
    const editor=()=>pasted && replacement?newEditor:searchField;
    const form={
        querySelector:selector=>selector.startsWith('textarea')?searchField:
            selector.startsWith('c-wiz')?(modal || otherModal?modalNode:null):token?{value:'visual-id'}:null,
        querySelectorAll:selector=>selector.startsWith('textarea')?(noEditor?[]:[editor()]):selector==='img'?(thumbnail?[image]:[]):
            selector.startsWith('[aria-busy')?(busy?[progress]:[]):
            selector.startsWith('input[type="submit"]')?(search?[button]:[]):
            [...(preview?[remove]:[]),...(ai?[aiButton]:[])]
    };
    const doc={
        querySelector:()=>removedForm?null:form,
        elementFromPoint:x=>obscured?null:x>=175?aiButton:x>=150?close:
            covered?null:x<35?editor():x<65?remove:x<95?button:x<125?image:progress
    };
    const context={
        location:{origin,pathname},window:{},innerWidth:250,innerHeight:100,atob,Uint8Array,
        getComputedStyle:()=>({visibility:'visible',opacity:'1'}),
        File:class {constructor(parts,name,props) {Object.assign(this,{parts,name},props);}},
        DataTransfer:class {files=[];items={add:file=>this.files.push(file)};},
        ClipboardEvent:class {constructor(type,attrs){Object.assign(this,{type},attrs);}},
        document:doc
    };
    return {
        pastes, count:()=>clicks, closes:()=>closes, focused:()=>doc.activeElement===editor(),
        openModal:()=>{covered=true;},
        run:(arg='AQID')=>vm.runInNewContext(`${uploadHelper}(${JSON.stringify(arg)})`,context),
        submit:(retry=false)=>vm.runInNewContext(`${submitHelper}(${retry})`,context)
    };
}
const good=cropFixture();
assert.equal(good.submit(),'stop','must not submit before the crop was supplied');
assert.equal(good.run(null),'ready','initial search field works without the modal');
assert.equal(good.pastes.length,0,'probing does not transmit');
assert.equal(good.run(),'delivered');
assert.equal(good.pastes[0].type,'paste');
assert.equal(good.pastes[0].bubbles,true);
const files=good.pastes[0].clipboardData.files;
assert.equal(files.length,1);
assert.equal(files[0].type,'image/jpeg');
assert.deepEqual([...files[0].parts[0]],[1,2,3],'only supplied crop bytes');
assert.equal(good.run(),'unavailable');
assert.equal(good.pastes.length,1,'no duplicate paste');
assert.equal(good.submit(),'wait','never submit a bare search bar');
assert.equal(good.count(),0);
for (const options of [{token:true}, {preview:true}, {thumbnail:true,search:false},
    {thumbnail:true,replacement:true,ai:true,search:false}]) {
    const staged=cropFixture(options);
    assert.equal(staged.run(),'delivered');
    assert.equal(staged.submit(),'enter','send Enter through the current editor, even after it was replaced');
    assert.equal(staged.focused(),true);
    assert.equal(staged.submit(),'stop');
    assert.equal(staged.count(),0);
}
const retryImage=cropFixture({thumbnail:true});
assert.equal(retryImage.run(),'delivered');
assert.equal(retryImage.submit(),'enter');
assert.equal(retryImage.submit(),'stop','no automatic double submission while waiting');
assert.equal(retryImage.submit(true),'submitted','explicit retry uses the real Search control');
assert.equal(retryImage.count(),1);
assert.equal(retryImage.pastes.length,1,'retry uses the existing crop, not another upload');
assert.equal(retryImage.submit(true),'stop','a second retry cannot click again');
assert.equal(good.submit(true),'wait','retry must be backed by staged image evidence');
const onlyButton=cropFixture({thumbnail:true,noEditor:true});
assert.equal(onlyButton.run(),'delivered');
assert.equal(onlyButton.submit(),'submitted','use Search only if no editable field is available');
assert.equal(onlyButton.count(),1);
for (const options of [{token:true,busy:true}, {token:true,search:false,focusable:false}]) {
    const staged=cropFixture(options);
    assert.equal(staged.run(),'delivered');
    assert.equal(staged.submit(),'wait');
    assert.equal(staged.count(),0);
}
for (const options of [{origin:'https://consent.google.com'}, {pathname:'/sorry/index'},
    {pathname:'/search'}]) {
    const denied=cropFixture(options);
    assert.equal(denied.run(),'unavailable');
    assert.equal(denied.pastes.length,0);
    assert.equal(denied.submit(),'stop');
}
for (const options of [{obscured:true}, {known:false}, {removedForm:true}, {query:'user typed'}]) {
    const fallback=cropFixture(options);
    assert.equal(fallback.run(),'wait');
    assert.equal(fallback.pastes.length,0);
}
const withModal=cropFixture({thumbnail:true,modal:true,search:false});
assert.equal(withModal.run(),'delivered');
withModal.openModal();
assert.equal(withModal.submit(),'wait');
assert.equal(withModal.closes(),1,'close the exact Lens panel only after a staged crop');
assert.equal(withModal.submit(),'enter');
assert.equal(withModal.submit(),'stop');
const busyModal=cropFixture({thumbnail:true,modal:true,busy:true,search:false});
assert.equal(busyModal.run(),'delivered');
busyModal.openModal();
assert.equal(busyModal.submit(),'wait');
assert.equal(busyModal.closes(),0,'do not close while upload still busy');
const unrelated=cropFixture({thumbnail:true,otherModal:true,search:false});
assert.equal(unrelated.run(),'delivered');
unrelated.openModal();
assert.equal(unrelated.submit(),'wait');
assert.equal(unrelated.closes(),0,'do not close other dialogs');
const aiOnlyButton=cropFixture({thumbnail:true,ai:true,search:false,noEditor:true});
assert.equal(aiOnlyButton.run(),'delivered');
assert.equal(aiOnlyButton.submit(),'wait','never click a separate AI Mode button automatically');
const dismissHelper=fs.readFileSync(process.argv[5],'utf8');
function guardFixture({origin='https://www.google.com',pathname='/',name='Search any image with Google Lens',
                        covered=false, initiallyOpen=false}={}) {
    let open=initiallyOpen, clicks=0, disconnects=0, observing=0, notify, poll, finish;
    const rect={left:10,top:10,width:20,height:20};
    const heading={getBoundingClientRect:()=>rect,closest:()=>null,textContent:name};
    const close={getBoundingClientRect:()=>rect,closest:()=>null,click:()=>{open=false;clicks++;}};
    const match={querySelector:s=>s==='h1'?heading:close};
    const context={
        location:{origin,pathname},window:{},innerWidth:100,innerHeight:100,
        document:{
            documentElement:{},
            querySelectorAll:selector=>open && selector.includes('NctdXc')?[match]:[],
            elementFromPoint:()=>covered?null:close
        },
        getComputedStyle:()=>({visibility:'visible',opacity:'1'}),
        MutationObserver:class {
            constructor(cb){notify=cb;}
            observe(){observing++;}
            disconnect(){disconnects++;notify=null;}
        },
        setInterval:cb=>{poll=cb;return 1;},clearInterval:()=>{poll=null;},
        setTimeout:cb=>{finish=cb;return 2;},clearTimeout:()=>{finish=null;}
    };
    return {
        start:()=>vm.runInNewContext(dismissHelper,context),
        popup:()=>{open=true;notify?.();},
        state:()=>({clicks,disconnects,observing}),
        stop:()=>finish?.(),
        submit:()=>{context.window.__screenScopeCropSubmitted=true;poll?.();},
    };
}
const early=guardFixture();
early.start();
early.start();
assert.equal(early.state().observing,1,'refresh must not start a second observer');
early.popup();
assert.equal(early.state().clicks,1,'dismiss on the mutation itself; no upload/preview marker needed');
early.submit();
assert.equal(early.state().disconnects,1);
early.popup();
assert.equal(early.state().clicks,1,'observer stopped on submission');
const existing=guardFixture({initiallyOpen:true});
existing.start();
assert.equal(existing.state().clicks,1,'close an already-present Lens dialog');
existing.stop();
assert.equal(existing.state().disconnects,1,'observer lifetime is bounded');
for(const options of [{origin:'https://consent.google.com'},{pathname:'/sorry/index'},
    {pathname:'/search'},{name:'Before you continue to Google'},{covered:true}]) {
    const untouched=guardFixture(options);
    untouched.start();
    untouched.popup();
    assert.equal(untouched.state().clicks,0,'never dismiss another dialog or click an obscured control');
}
const allHelper=fs.readFileSync(process.argv[6],'utf8');
function allFixture({href='https://www.google.com/search?udm=50&vsrid=test', target='/search?vsrid=test',
                     allLabel='All', aiLabel='AI Mode', activeAI=false, activeAll=false, obscured=false,
                     notInNav=false, disabled=false, missingInitially=false}={}) {
    const location=new URL(href);
    const nav={};
    let clicks=0, shown=!missingInitially;
    const rect=left=>({left,top:25,width:20,height:20});
    const all={
        getBoundingClientRect:()=>rect(10),
        textContent:allLabel, disabled,
        closest:s=>s.startsWith('nav')&&!notInNav?nav:null,
        getAttribute:name=>({href:target,'aria-selected':activeAll?'true':null})[name]??null,
        click:()=>clicks++
    };
    const ai={
        getBoundingClientRect:()=>rect(50),
        textContent:aiLabel,closest:s=>s.startsWith('nav')?nav:null,
        getAttribute:name=>name==='aria-current' && activeAI?'page':null
    };
    const context={
        location,window:{},URL,innerWidth:100,innerHeight:100,
        document:{
            querySelectorAll:()=>shown?[all,ai]:[ai],
            elementFromPoint:x=>obscured?null:x<35?all:ai
        }
    };
    return { clicks:()=>clicks, show:()=>{shown=true;}, run:()=>vm.runInNewContext(allHelper,context) };
}
for(const options of [{},{target:'#'},{href:'https://www.google.com/aimode',target:'/search?vsrid=abc'},
  {allLabel:'Tutti',aiLabel:'Modalità AI'},{href:'https://www.google.com/search?vsrid=test',activeAI:true}]) {
    const outcome=allFixture(options);
    assert.equal(outcome.run(),'switched');
    assert.equal(outcome.run(),'stop');
    assert.equal(outcome.clicks(),1,'activate only the actual result tab once');
}
const delayed=allFixture({missingInitially:true});
assert.equal(delayed.run(),'wait','the result navigation may still be rendering');
delayed.show();
assert.equal(delayed.run(),'switched');
for(const options of [{target:'https://example.com/search?vsrid=test'},{target:'/search?udm=50'},{target:'/?q=test'},
  {target:'/search?q=text+without+the+image'},{target:'/search?vsrid=other-image'},
  {target:'https://accounts.google.com/'},{disabled:true},{activeAll:true},{obscured:true},{notInNav:true,target:'#'},
  {href:'https://www.google.com/search?vsrid=test'},{href:'https://www.google.com/sorry/index'},
  {href:'https://consent.google.com/search?udm=50'},{href:'https://www.google.com/?udm=50'}]) {
    const outcome=allFixture(options);
    outcome.run();
    assert.equal(outcome.clicks(),0,'ignore non-AI results, other links and hidden or selected tabs');
}
const linkHelper=fs.readFileSync(process.argv[7],'utf8');
function linkFixture({url='https://www.google.com/search?vsrid=test',target=null,attrs={},
                      blocked=false,hitChild=false,roleButton=false}={}) {
  const calls=[];
  const root={matches:()=>false,parentElement:null,getAttribute:()=>null};
  const link={matches:selector=>selector.startsWith('a,'),parentElement:root,
      getAttribute:key=>key==='href'?target:attrs[key]??null};
  const title={matches:selector=>blocked?selector.startsWith('button,'):roleButton?selector==='[role="button"]':false,
      parentElement:link,getAttribute:()=>null};
  const context={location:new URL(url),URL,
      innerWidth:600,innerHeight:1000,window:{visualViewport:{width:360,height:720}},
      document:{elementFromPoint:(x,y)=>{calls.push([x,y]);return hitChild?title:link;}}};
  const check=(x=.25,y=.5)=>vm.runInNewContext(linkHelper+ `(${x},${y})`,context);
  return {check,calls};
}
const blueTitle=linkFixture({target:'https://www.youtube.com/watch?v=fixture',hitChild:true});
assert.equal(blueTitle.check(),'https://www.youtube.com/watch?v=fixture','tap a heading nested in a normal result link');
assert.deepEqual(blueTitle.calls,[[90,180]],'scale the real Android width-relative touch into the visual viewport');
assert.equal(blueTitle.check(.25,2.1),null,'reject taps outside the viewport');
assert.deepEqual(blueTitle.calls,[[90,180]],'do not hit-test outside the viewport');
assert.equal(linkFixture({target:'/url?q=https%3A%2F%2Fsupport.apple.com%2Fexample'}).check(),
  'https://www.google.com/url?q=https%3A%2F%2Fsupport.apple.com%2Fexample','native code receives and decodes the real Google result URL');
assert.equal(linkFixture({target:'#',attrs:{'data-url':'https://www.amazon.it/dp/TEST2'}}).check(),
  'https://www.amazon.it/dp/TEST2','explicit merchant target on a link-like tile');
const intent='intent://www.youtube.com/watch?v=fixture#Intent;scheme=https;S.browser_fallback_url=https%3A%2F%2Fm.youtube.com%2Fwatch%3Fv%3Dfixture;end';
assert.equal(linkFixture({target:intent}).check(),intent,'delegate an explicit intent fallback to native validation');
for (const options of [
  {target:'/imgres?imgurl=https://example.com/p.jpg',attrs:{'data-url':'https://example.com/merchant'}},
  {target:'/search?vsrid=test'},
  {target:'https://www.youtube.com/watch?v=fixture',hitChild:true,blocked:true},
  {target:'https://www.youtube.com/watch?v=fixture',hitChild:true,roleButton:true},
  {target:'https://www.youtube.com/watch?v=fixture',url:'https://consent.google.com/search?vsrid=test'},
  {target:'https://user:pass@example.com/'},{target:'market://details?id=app'},{target:'javascript:alert(1)'},
]) assert.equal(linkFixture(options).check(),null,'do not replace previews, controls, unsafe URLs or other pages');
console.log('Lens helpers passed upload, submission, AI Mode to All and title hit-test fixtures.');
JS
