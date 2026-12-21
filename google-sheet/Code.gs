/**
 * Daily habits: Google Sheet sync backend.
 * Paste this whole file into Extensions > Apps Script of your Google Sheet,
 * set TOKEN to the token shown in the app, then Deploy > New deployment > Web app
 * (Execute as: Me, Who has access: Anyone) and paste the Web app URL into the app.
 */
var TOKEN = 'PASTE-YOUR-TOKEN-HERE';
var COLS = ['lists', 'cats', 'items', 'days', 'challenges'];

function doGet(e) {
  return out({ ok: true, app: 'daily-habits', note: 'Send POST requests from the app.' });
}

function doPost(e) {
  var p = {};
  try { p = JSON.parse(e.postData.contents); } catch (err) { return out({ ok: false, error: 'bad request' }); }
  if (p.token !== TOKEN) return out({ ok: false, error: 'wrong token' });
  var lock = LockService.getScriptLock();
  lock.waitLock(25000);
  try {
    if (p.action === 'ping') return out({ ok: true, app: 'daily-habits' });
    if (p.action === 'pull') return out({ ok: true, data: readAll() });
    if (p.action === 'push') {
      var n = applyOps(p.ops || []);
      try { refreshViews(); } catch (err) { /* readable tabs are optional */ }
      return out({ ok: true, n: n });
    }
    return out({ ok: false, error: 'unknown action' });
  } finally {
    lock.releaseLock();
  }
}

function out(o) {
  return ContentService.createTextOutput(JSON.stringify(o)).setMimeType(ContentService.MimeType.JSON);
}

function dataSheet() {
  var ss = SpreadsheetApp.getActiveSpreadsheet();
  var sh = ss.getSheetByName('_data');
  if (!sh) {
    sh = ss.insertSheet('_data');
    sh.getRange(1, 1, 1, 4).setValues([['collection', 'id', 'json', 'updated']]).setFontWeight('bold');
    sh.setFrozenRows(1);
  }
  return sh;
}

function readRows() {
  var sh = dataSheet();
  var last = sh.getLastRow();
  if (last < 2) return [];
  return sh.getRange(2, 1, last - 1, 4).getValues();
}

function readAll() {
  var data = { lists: {}, cats: {}, items: {}, days: {}, challenges: {} };
  readRows().forEach(function (r) {
    if (!data[r[0]]) return;
    try { data[r[0]][r[1]] = JSON.parse(r[2]); } catch (err) {}
  });
  return data;
}

function applyOps(ops) {
  var rows = readRows();
  var index = {};
  rows.forEach(function (r, i) { index[r[0] + '|' + r[1]] = i; });
  var now = new Date().toISOString();
  var n = 0;
  ops.forEach(function (op) {
    if (!op || COLS.indexOf(op.c) < 0 || !op.i) return;
    var k = op.c + '|' + op.i;
    if (op.o === null || op.o === undefined) {
      if (k in index) { rows[index[k]] = null; delete index[k]; }
    } else {
      var row = [op.c, String(op.i), JSON.stringify(op.o), now];
      if (k in index) rows[index[k]] = row; else { index[k] = rows.length; rows.push(row); }
    }
    n++;
  });
  rows = rows.filter(function (r) { return r; });
  var sh = dataSheet();
  if (sh.getLastRow() > 1) sh.getRange(2, 1, sh.getLastRow() - 1, 4).clearContent();
  if (rows.length) sh.getRange(2, 1, rows.length, 4).setValues(rows);
  return n;
}

/* ---------- readable tabs (rebuilt after every change) ---------- */
function refreshViews() {
  var d = readAll();
  var ss = SpreadsheetApp.getActiveSpreadsheet();
  var listName = function (id) { return (d.lists[id] && d.lists[id].name) || ''; };
  var catName = function (id) { return (d.cats[id] && d.cats[id].name) || (id ? id.charAt(0).toUpperCase() + id.slice(1) : ''); };
  var rep = function (it) {
    var r = it.repeat || {};
    if (!it.start) return 'No date';
    if (!r.unit || r.unit === 'none') return 'Once (' + it.start + ')';
    var t = r.unit === 'flex' ? (r.per || 1) + 'x a week' : 'Every ' + (r.every > 1 ? r.every + ' ' : '') + r.unit + (r.every > 1 ? 's' : '');
    if (r.unit === 'week' && r.days && r.days.length) t += ' on ' + r.days.map(function (x) { return ['Sun', 'Mon', 'Tue', 'Wed', 'Thu', 'Fri', 'Sat'][x]; }).join(', ');
    if (r.end === 'after') t += ', ' + r.count + ' times';
    if (r.end === 'on' && r.until) t += ', until ' + r.until;
    return t;
  };
  var items = Object.keys(d.items).map(function (id) { var x = d.items[id]; x.id = id; return x; })
    .sort(function (a, b) { return (a.order || 0) - (b.order || 0); });

  var v = ss.getSheetByName('Habits & tasks') || ss.insertSheet('Habits & tasks', 0);
  v.clearContents();
  var rows = [['Type', 'Title', 'List', 'Category', 'Repeats', 'Starts', 'Time', 'Daily goal', 'Deadline', 'Details']];
  items.forEach(function (x) {
    rows.push([x.kind === 'habit' ? 'Habit' : 'Task', x.title || '', listName(x.list), (x.cats && x.cats.length ? x.cats : [x.cat]).filter(String).map(catName).join(', '), rep(x), x.start || '', x.time || '',
      x.kind === 'habit' ? (x.target || 1) + (x.unit ? ' ' + x.unit : '') : '', x.due || '', x.details || '']);
  });
  v.getRange(1, 1, rows.length, rows[0].length).setValues(rows);
  v.getRange(1, 1, 1, rows[0].length).setFontWeight('bold');
  v.setFrozenRows(1);

  var habits = items.filter(function (x) { return x.kind === 'habit'; });
  var p = ss.getSheetByName('Progress') || ss.insertSheet('Progress', 1);
  p.clearContents();
  var dates = Object.keys(d.days).sort().reverse();
  var prow = [['Date'].concat(habits.map(function (h) { return h.title; }))];
  dates.forEach(function (k) {
    var day = d.days[k] || {}, h = day.h || {}, s = day.s || {};
    prow.push([k].concat(habits.map(function (x) {
      if (s[x.id]) return 'skipped';
      var c = h[x.id] || 0, tg = x.target || 1;
      return c ? (tg > 1 ? c + '/' + tg : '✓') : '';
    })));
  });
  p.getRange(1, 1, prow.length, prow[0].length).setValues(prow);
  p.getRange(1, 1, 1, prow[0].length).setFontWeight('bold');
  p.setFrozenRows(1);
  p.setFrozenColumns(1);
}
