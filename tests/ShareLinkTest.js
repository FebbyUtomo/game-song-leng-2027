'use strict';
// Run: node tests/ShareLinkTest.js
const fs = require('fs');
const assert = require('assert');
const source = fs.readFileSync(__dirname + '/../web/game.js', 'utf8');
const match = source.match(/function parseShareParams\(search\) \{[\s\S]*?\n\}/);
assert(match, 'parseShareParams not found in web/game.js');
const parseShareParams = eval('(' + match[0] + ')');

assert.deepStrictEqual(parseShareParams('?ruang=12345678&mode=join'),
  {code: '12345678', mode: 'join'});
assert.deepStrictEqual(parseShareParams('?ruang=87654321&mode=tonton'),
  {code: '87654321', mode: 'tonton'});
assert.strictEqual(parseShareParams('?ruang=123&mode=join'), null);
assert.strictEqual(parseShareParams('?ruang=1234567a&mode=join'), null);
assert.strictEqual(parseShareParams('?ruang=12345678&mode=admin'), null);
assert.strictEqual(parseShareParams('?mode=join'), null);
assert.strictEqual(parseShareParams(''), null);
// A player token in the URL must never be picked up.
assert.deepStrictEqual(parseShareParams('?ruang=12345678&mode=join&token=secret'),
  {code: '12345678', mode: 'join'});
console.log('Link share ruang lulus.');
