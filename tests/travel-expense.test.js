'use strict'

const assert = require('node:assert/strict')
const fs = require('node:fs')
const path = require('node:path')
const test = require('node:test')
const vm = require('node:vm')

const ASSET_DIR = path.resolve(__dirname, '..', 'app', 'src', 'main', 'assets', 'travel-expense')

function loadTravelExpense() {
  const memory = new Map()
  const window = {}
  const context = {
    window,
    localStorage: {
      getItem(key) {
        return memory.has(key) ? memory.get(key) : null
      },
      setItem(key, value) {
        memory.set(key, String(value))
      },
      removeItem(key) {
        memory.delete(key)
      }
    }
  }
  vm.createContext(context)
  for (const file of ['store.js', 'xlsx.js', 'excel.js']) {
    vm.runInContext(
      fs.readFileSync(path.join(ASSET_DIR, file), 'utf8'),
      context,
      { filename: file }
    )
  }
  return {
    store: window.TravelExpenseStore,
    xlsx: window.TravelExpenseXlsx,
    excel: window.TravelExpenseExcel
  }
}

function categoryNames(store) {
  return store.getCategories().map((item) => item.name)
}

function hasLoneSurrogate(text) {
  for (let i = 0; i < text.length; i++) {
    const code = text.charCodeAt(i)
    if (code >= 0xD800 && code <= 0xDBFF) {
      const low = i + 1 < text.length ? text.charCodeAt(i + 1) : 0
      if (low < 0xDC00 || low > 0xDFFF) return true
      i += 1
    } else if (code >= 0xDC00 && code <= 0xDFFF) {
      return true
    }
  }
  return false
}

test('恢复默认类目能还原被改过的内置名称', () => {
  const { store } = loadTravelExpense()
  assert.deepEqual(Array.from(categoryNames(store)), ['打车', '餐饮', '火车飞机', '住宿', '出行保险', '其他'])

  assert.equal(store.renameCategory('cat_city', '包车').ok, true)
  assert.equal(store.getCategories()[0].name, '包车')
  assert.equal(store.resetCategories().ok, true)
  assert.deepEqual(Array.from(categoryNames(store)), ['打车', '餐饮', '火车飞机', '住宿', '出行保险', '其他'])
})

test('排序和删除后恢复默认类目仍能还原六项配置', () => {
  const { store } = loadTravelExpense()
  assert.equal(store.moveCategory('cat_meal', 'up').ok, true)
  assert.equal(store.deleteCategory('cat_insurance').ok, true)
  assert.deepEqual(Array.from(categoryNames(store)), ['餐饮', '打车', '火车飞机', '住宿', '其他'])

  assert.equal(store.resetCategories().ok, true)
  const categories = store.getCategories()
  assert.deepEqual(
    Array.from(categories, (item) => item.name),
    ['打车', '餐饮', '火车飞机', '住宿', '出行保险', '其他']
  )
  assert.deepEqual(Array.from(categories, (item) => item.order), [0, 1, 2, 3, 4, 5])
})

test('Sheet 名大小写不敏感去重并清理保留名和非法字符', () => {
  const { excel } = loadTravelExpense()
  const used = []
  assert.equal(excel.cleanSheetName('Trip', used), 'Trip')
  assert.equal(excel.cleanSheetName('trip', used), 'trip(2)')
  assert.equal(excel.cleanSheetName('  \'report\'\n\t', used), 'report')
  assert.equal(excel.cleanSheetName('项目/一:二*三?四[五]', used), '项目_一_二_三_四_五_')
  assert.equal(excel.cleanSheetName('History', used), 'History_')
  assert.equal(excel.cleanSheetName('history', used), 'History_(2)')
})

test('Sheet 名按 Unicode 码点截断且不拆开 emoji', () => {
  const { excel } = loadTravelExpense()
  const result = excel.cleanSheetName('😀'.repeat(40) + '中文', [])
  assert.equal(Array.from(result).length, 31)
  assert.equal(result, '😀'.repeat(31))
  assert.equal(hasLoneSurrogate(result), false)
})

test('XML 文本移除非法控制字符和孤立代理项后正常转义', () => {
  const { xlsx } = loadTravelExpense()
  const result = xlsx.escapeXml('a\u0000b\u0001c\uD800d\uDC00e\uFFFE\uFFFF\r\n\t&<>"')
  assert.equal(result, 'abcde\n\t&amp;&lt;&gt;&quot;')
  assert.equal(hasLoneSurrogate(result), false)
})

test('正常行程能生成含唯一 Sheet 的 xlsx 字节', () => {
  const { store, xlsx, excel } = loadTravelExpense()
  const trips = [
    {
      id: 'trip_1',
      name: 'Trip',
      startDate: '2026-01-01',
      endDate: '2026-01-02',
      status: 'ongoing',
      createdAt: 1
    },
    {
      id: 'trip_2',
      name: 'trip',
      startDate: '2026-02-01',
      endDate: '2026-02-02',
      status: 'paid',
      createdAt: 2
    }
  ]
  const expenses = [{
    id: 'expense_1',
    tripId: 'trip_1',
    categoryId: 'cat_meal',
    amountCents: 1234,
    date: '2026-01-01',
    note: 'A&B\u0000',
    hasInvoice: true,
    createdAt: 3
  }]

  const sheets = excel.buildSheets(trips, expenses, store.getCategories())
  const lowered = sheets.map((sheet) => sheet.name.toLowerCase())
  assert.equal(new Set(lowered).size, lowered.length)

  const bytes = xlsx.buildWorkbook(sheets, new Date(2026, 0, 2))
  assert.equal(Object.prototype.toString.call(bytes), '[object Uint8Array]')
  assert.ok(bytes.length > 100)
  assert.deepEqual(Array.from(bytes.slice(0, 4)), [0x50, 0x4B, 0x03, 0x04])

  const decoded = new TextDecoder().decode(bytes)
  assert.match(decoded, /<worksheet/)
  assert.match(decoded, /A&amp;B/)
  assert.doesNotMatch(decoded, /A&B\u0000/)
})
