/**
 * BAPOps trip log - Google Apps Script web app.
 *
 * Receives trips from the BAPOps Android app and keeps two tabs:
 *
 *   All Entries   - the running history. Every save, edit and delete adds a
 *                   new row; nothing here is ever changed or removed.
 *   Current Trips - one row per real trip. An edit updates its row in place;
 *                   a deleted trip is removed. Total your mileage from here,
 *                   e.g. TBAP miles:  =SUMIF('Current Trips'!M:M, "501", 'Current Trips'!L:L)
 *                   (adjust the letters if you move columns).
 *
 * Trip ID = MMDDYYHHMM (when the trip was first saved) + the last 3 digits of
 * its starting odometer. Edited trips show as E-<id>, deleted as D-<id>.
 *
 * Columns are found by their header text, so you can reorder, resize or hide
 * them - just don't rename the headers. Your own extra columns are left alone.
 * The hidden "Sync Key" / "Entry Key" columns are what the app matches on.
 *
 * Only TBAP (501) and HTS/Work (1099) trips are logged - unlogged mileage is
 * personal. Every request must carry the secret stored in this project's
 * Script Properties as SECRET; anything without it is refused.
 */

var CURRENT = 'Current Trips';
var ALL = 'All Entries';
var TRIP_FIELDS = [
  'Date', 'Start Odometer', 'Start Lat', 'Start Lng', 'Start Address',
  'End Odometer', 'End Lat', 'End Lng', 'End Address', 'Miles', 'Tag',
  'Logged At', 'Updated At'
];
var CURRENT_HEADERS = ['Trip ID', 'Status'].concat(TRIP_FIELDS, ['Sync Key']);
var ALL_HEADERS = ['Trip ID', 'Status', 'Status Date'].concat(TRIP_FIELDS, ['Entry Key']);
var TAGS = { '501': true, '1099': true };

function doPost(e) {
  var body;
  try {
    body = JSON.parse(e.postData.contents);
  } catch (err) {
    return reply_({ ok: false, error: 'bad request' });
  }

  var secret = PropertiesService.getScriptProperties().getProperty('SECRET');
  if (!secret || body.secret !== secret) {
    return reply_({ ok: false, error: 'unauthorized' });
  }

  var lock = LockService.getScriptLock();
  lock.waitLock(20000);
  try {
    if (body.action === 'ping') {
      tab_(CURRENT, CURRENT_HEADERS, 'Sync Key');
      tab_(ALL, ALL_HEADERS, 'Entry Key');
      return reply_({ ok: true });
    }

    var key = String(body.sync_key || '');
    if (!/^[0-9a-f-]{16,40}$/i.test(key)) return reply_({ ok: false, error: 'missing or invalid sync_key' });
    var t = body.trip || {};
    var tripNumber = String(t.trip_number || '');
    if (!/^\d{13}$/.test(tripNumber)) return reply_({ ok: false, error: 'missing or invalid trip_number' });
    var tag = String(t.tag || '');
    if (!TAGS[tag]) return reply_({ ok: false, error: 'tag must be 501 or 1099' });
    var updatedMs = Number(t.updated_ms);
    if (!updatedMs) return reply_({ ok: false, error: 'missing updated_ms' });

    var fields = {
      'Date': text_(t.date),
      'Start Odometer': num_(t.start_odometer),
      'Start Lat': num_(t.start_lat),
      'Start Lng': num_(t.start_lng),
      'Start Address': text_(t.start_address),
      'End Odometer': num_(t.end_odometer),
      'End Lat': num_(t.end_lat),
      'End Lng': num_(t.end_lng),
      'End Address': text_(t.end_address),
      'Miles': num_(t.miles),
      'Tag': "'" + tag,
      'Logged At': text_(t.logged_at),
      'Updated At': text_(t.updated_at)
    };

    var status, prefix;
    if (body.action === 'delete') {
      status = 'Deleted'; prefix = 'D-';
    } else if (body.action === 'upsert') {
      status = t.edited ? 'Edited' : 'Original'; prefix = t.edited ? 'E-' : '';
    } else {
      return reply_({ ok: false, error: 'unknown action' });
    }

    // 1. History: one new row per change. A retried upload carries the same
    //    Entry Key, so it is never logged twice.
    var all = tab_(ALL, ALL_HEADERS, 'Entry Key');
    var entryKey = key + ':' + status + ':' + updatedMs;
    if (!findRow_(all.sheet, all.cols['Entry Key'], entryKey)) {
      var entry = copy_(fields);
      entry['Trip ID'] = "'" + prefix + tripNumber;
      entry['Status'] = status;
      // When the edit or delete happened; blank for an Original entry.
      entry['Status Date'] = status === 'Original' ? '' : text_(t.updated_at);
      entry['Entry Key'] = "'" + entryKey;
      all.sheet.appendRow(rowValues_(all, null, entry));
    }

    // 2. Current: update in place, or remove when deleted.
    var cur = tab_(CURRENT, CURRENT_HEADERS, 'Sync Key');
    var row = findRow_(cur.sheet, cur.cols['Sync Key'], key);
    if (status === 'Deleted') {
      if (row) cur.sheet.deleteRow(row);
    } else {
      var current = copy_(fields);
      current['Trip ID'] = "'" + prefix + tripNumber;
      current['Status'] = status;
      current['Sync Key'] = "'" + key;
      if (row) {
        cur.sheet.getRange(row, 1, 1, cur.width).setValues([rowValues_(cur, row, current)]);
      } else {
        cur.sheet.appendRow(rowValues_(cur, null, current));
      }
    }
    return reply_({ ok: true });
  } finally {
    lock.releaseLock();
  }
}

function doGet() {
  return reply_({ ok: true, app: 'BAPOps trip log' });
}

/**
 * The named tab with its header -> column map. Creates the tab (bold, frozen
 * header row; key column hidden) if it doesn't exist, and adds any missing
 * header at the end, so a rearranged tab keeps working.
 */
function tab_(name, headers, keyHeader) {
  var ss = SpreadsheetApp.getActiveSpreadsheet();
  var sheet = ss.getSheetByName(name);
  if (!sheet) {
    sheet = ss.insertSheet(name);
    sheet.getRange(1, 1, 1, headers.length).setValues([headers]).setFontWeight('bold');
    sheet.setFrozenRows(1);
    sheet.hideColumns(headers.indexOf(keyHeader) + 1);
  }
  if (name === ALL) upgradeStatusDate_(sheet);
  var width = Math.max(sheet.getLastColumn(), 1);
  var found = sheet.getRange(1, 1, 1, width).getValues()[0];
  var cols = {};
  for (var i = 0; i < found.length; i++) {
    var h = String(found[i]).trim();
    if (h && !cols[h]) cols[h] = i + 1;
  }
  for (var j = 0; j < headers.length; j++) {
    if (!cols[headers[j]]) {
      width = sheet.getLastColumn() + 1;
      sheet.getRange(1, width).setValue(headers[j]).setFontWeight('bold');
      cols[headers[j]] = width;
    }
  }
  return { sheet: sheet, cols: cols, width: Math.max(sheet.getLastColumn(), width) };
}

/**
 * Tabs made before "Deleted At" became "Status Date": rename the header in
 * place and fill the date for earlier Edited rows from their Updated At.
 */
function upgradeStatusDate_(sheet) {
  var width = sheet.getLastColumn();
  if (width < 1) return;
  var heads = sheet.getRange(1, 1, 1, width).getValues()[0].map(function (h) { return String(h).trim(); });
  var old = heads.indexOf('Deleted At');
  if (old < 0 || heads.indexOf('Status Date') >= 0) return;
  sheet.getRange(1, old + 1).setValue('Status Date');
  var st = heads.indexOf('Status'), up = heads.indexOf('Updated At');
  var last = sheet.getLastRow();
  if (st < 0 || up < 0 || last < 2) return;
  var rows = sheet.getRange(2, 1, last - 1, width).getValues();
  for (var i = 0; i < rows.length; i++) {
    if (rows[i][st] === 'Edited' && rows[i][old] === '') {
      sheet.getRange(i + 2, old + 1).setValue(rows[i][up]);
    }
  }
}

/** A full row for the tab: existing cells kept (your own columns), ours filled in. */
function rowValues_(tab, row, values) {
  var out;
  if (row) {
    out = tab.sheet.getRange(row, 1, 1, tab.width).getValues()[0];
  } else {
    out = [];
    for (var i = 0; i < tab.width; i++) out.push('');
  }
  for (var h in values) {
    if (tab.cols[h]) out[tab.cols[h] - 1] = values[h];
  }
  return out;
}

function findRow_(sheet, col, value) {
  var last = sheet.getLastRow();
  if (last < 2 || !col) return 0;
  var vals = sheet.getRange(2, col, last - 1, 1).getValues();
  for (var i = 0; i < vals.length; i++) {
    if (String(vals[i][0]) === value) return i + 2;
  }
  return 0;
}

function copy_(o) {
  var c = {};
  for (var k in o) c[k] = o[k];
  return c;
}

function num_(v) {
  return (v === null || v === undefined || v === '' || isNaN(Number(v))) ? '' : Number(v);
}

// Text from the phone is never treated as a formula.
function text_(v) {
  var s = (v === null || v === undefined) ? '' : String(v).slice(0, 500);
  return /^[=+\-@]/.test(s) ? "'" + s : s;
}

function reply_(obj) {
  return ContentService.createTextOutput(JSON.stringify(obj))
    .setMimeType(ContentService.MimeType.JSON);
}
