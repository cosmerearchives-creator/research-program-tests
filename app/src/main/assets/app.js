'use strict';
const $ = id => document.getElementById(id);
const key = 'bookshelf.v1';
let books = JSON.parse(localStorage.getItem(key) || '[]');
let tab = 'owned', editing = -1, pending;
const clean = value => value.replace(/[\s-]/g,'').toUpperCase();

function canonical(value) {
  const code = clean(value);
  if (/^\d{9}[\dX]$/.test(code)) {
    const sum = [...code].reduce((s,d,i)=>s+(10-i)*(d==='X'?10:Number(d)),0);
    if (sum%11) return '';
    return withCheck('978'+code.slice(0,9));
  }
  return /^97[89]\d{10}$/.test(code) && withCheck(code.slice(0,12))===code ? code : '';
}
function withCheck(prefix) {
  const sum = [...prefix].reduce((s,d,i)=>s+Number(d)*(i%2?3:1),0);
  return prefix + ((10-sum%10)%10);
}
function cover(img,code) {
  img.hidden = true;
  img.onload = () => img.hidden = false;
  img.onerror = () => img.hidden = true;
  if (code) img.src = 'https://covers.openlibrary.org/b/isbn/'+code+'-M.jpg?default=false';
  else img.removeAttribute('src');
}
function render() {
  for(const id of ['owned','wish']) {
    $(id).classList.toggle('active',tab===id);
    $(id).setAttribute('aria-pressed',String(tab===id));
  }
  const query = $('search').value.trim().toLowerCase();
  $('shelf').replaceChildren();
  let count = 0;
  books.forEach((b,index)=>{
    if (b.collection!==tab) return;
    if (!(b.title+' '+b.author).toLowerCase().includes(query) &&
        !(clean(query) && b.isbn.includes(canonical(query)||clean(query)))) return;
    count++;
    const item = document.createElement('button');
    item.className = 'volume';
    item.innerHTML = '<span class="cover"><span></span><img loading="lazy" alt=""></span><span class="wood"></span><strong></strong><small></small>';
    item.querySelector('.cover span').textContent = b.title;
    item.querySelector('strong').textContent = b.title;
    item.querySelector('small').textContent = b.author;
    cover(item.querySelector('img'),b.isbn);
    item.onclick = ()=>openBook(index);
    $('shelf').append(item);
  });
  $('total').textContent = count+' book'+(count===1?'':'s');
  $('empty').hidden = !!count;
  $('intro').textContent = query?'No matching books':tab==='owned'?'Your first shelf awaits':'What’s on your reading list?';
  $('hint').textContent = query?'Try another title, author or ISBN.':tab==='owned'?'Scan a barcode or add a book by hand to see its cover here.':'Save books here and move them to your shelf when you get them.';
  $('quick').hidden = !!query;
}
function switchTab(id) {
  tab = id;
  $('search').value = '';
  render();
}
function openBook(index=-1) {
  editing = index;
  const b = books[index] || {collection:tab};
  for(const field of ['title','author','isbn','collection']) $(field).value = b[field] || '';
  $('heading').textContent = index<0?'Add a book':'Edit book';
  $('remove').hidden = index<0;
  $('remove').textContent = 'Remove book';
  $('message').textContent = '';
  cover($('preview'),b.isbn);
  $('editor').showModal();
}
function scan() {
  if (!navigator.userAgent.includes('wv')) {
    $('message').textContent = 'Scanning is available in the Android app. Enter an ISBN below.';
    return;
  }
  location.href = 'bookshelf://scan';
}
function receiveISBN(value) {
  if (!$('editor').open) openBook();
  $('isbn').value = value;
  lookup();
}
async function lookup() {
  pending?.abort();
  const code = canonical($('isbn').value);
  const status = $('message');
  if (!code) {
    status.textContent = 'Check the ISBN. Use the 10 or 13 digits on the book.';
    return;
  }
  const existing = books.findIndex(b=>b.isbn===code);
  if (existing>=0 && existing!==editing) {
    openBook(existing);
    status.textContent = 'Already saved. Change the collection below to move this book.';
    return;
  }
  cover($('preview'),code);
  status.textContent = 'Looking up this edition…';
  const request = pending = new AbortController();
  const timer = setTimeout(()=>request.abort(),10000);
  const before = [$('title').value,$('author').value];
  try {
    const response = await fetch('https://openlibrary.org/api/books?format=json&jscmd=data&bibkeys=ISBN:'+code,{signal:request.signal});
    if (!response.ok) throw Error();
    const info = (await response.json())['ISBN:'+code];
    if (request!==pending) return;
    if (!info?.title) {
      status.textContent = 'Edition not found. Add the details by hand.';
      return;
    }
    if ($('title').value===before[0]) $('title').value = info.title;
    if ($('author').value===before[1]) $('author').value = (info.authors||[]).map(a=>a.name).join(', ');
    status.textContent = 'Check the details before saving.';
  } catch {
    if (request===pending) status.textContent = 'Couldn’t reach Open Library. Retry or enter details below.';
  } finally {
    clearTimeout(timer);
  }
}
function cancelLookup() {
  pending?.abort();
  pending = null;
}
function persist(next,destination) {
  try {
    localStorage.setItem(key,JSON.stringify(next));
  } catch {
    $('message').textContent = 'Device storage unavailable. Changes were not saved.';
    return;
  }
  books = next;
  $('editor').close();
  switchTab(destination);
}
$('book').onsubmit = event=>{
  event.preventDefault();
  const b = {title:$('title').value.trim(),author:$('author').value.trim(),
    isbn:canonical($('isbn').value),collection:$('collection').value};
  if (!b.title || ($('isbn').value.trim() && !b.isbn)) {
    $('message').textContent = !b.title?'Enter a title.':'Check the ISBN or leave it blank.';
    return;
  }
  if (b.isbn && books.some((other,i)=>i!==editing && other.isbn===b.isbn)) {
    $('message').textContent = 'This edition is already saved. Tap Look up to edit it.';
    return;
  }
  const next = books.slice();
  if (editing<0) next.unshift(b);
  else next[editing] = b;
  persist(next,b.collection);
};
$('remove').onclick = ()=>{
  if ($('remove').textContent==='Confirm removal') persist(books.filter((_,i)=>i!==editing),tab);
  else $('remove').textContent = 'Confirm removal';
};
$('isbn').oninput = ()=>{
  cancelLookup();
  $('message').textContent = '';
  cover($('preview'),'');
};
$('isbn').onkeydown = e=>{
  if (e.key==='Enter') { e.preventDefault(); lookup(); }
};
$('editor').onclose = cancelLookup;
$('close').onclick = ()=>$('editor').close();
$('quick').onclick = ()=>{openBook();scan()};
$('add').onclick = ()=>openBook();
$('lookup').onclick = lookup;
$('scan').onclick = scan;
$('owned').onclick = ()=>switchTab('owned');
$('wish').onclick = ()=>switchTab('wish');
$('search').oninput = render;
render();
