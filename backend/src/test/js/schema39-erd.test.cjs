const assert = require('node:assert/strict');
const fs = require('node:fs');
const path = require('node:path');
const { test } = require('node:test');
const vm = require('node:vm');

const script = path.resolve(__dirname, '../../../scripts/schema39/erd.cjs');
const mapping = JSON.parse(fs.readFileSync(path.join(path.dirname(script), 'sql/table-map.json'), 'utf8'));
const root = path.resolve(path.dirname(script), '../../..');

function fixtureCatalog() {
  if (process.env.GCMB_ERD_CATALOG) {
    return JSON.parse(fs.readFileSync(process.env.GCMB_ERD_CATALOG, 'utf8').replace(/^\uFEFF/, ''));
  }
  const names = [...new Set(Object.values(mapping).map((entry) => entry.storage))].sort();
  const tables = Object.fromEntries(names.map((name, index) => {
    const keys = Array.from({ length: index < 2 ? 9 : 8 }, (_, position) => {
      const column = `reference_${position + 1}`;
      return {
        name: `${name}_${column}_fk`, kind: 'f', columns: [column], ref_columns: ['id'],
        reference: names[(index + position + 1) % names.length],
        definition: `FOREIGN KEY (${column}) REFERENCES table(id)`,
      };
    });
    return [name, {
      columns: [
        { name: 'id', type: 'uuid', required: true },
        ...keys.map(({ columns: [name] }, key) => ({ name, type: 'timestamp with time zone', required: key % 2 === 0 })),
      ],
      constraints: [{ name: `${name}_pk`, kind: 'p', columns: ['id'], definition: 'PRIMARY KEY (id)' }, ...keys],
      indexes: [
        { unique: true, definition: 'USING btree (reference_1)' },
        { unique: true, expressions: true, definition: 'USING btree (lower(reference_2))' },
        { unique: false, definition: 'USING btree (reference_3)' },
      ],
    }];
  }));
  return { tables, views: { sample_report: { sql: 'SELECT 1' } } };
}

function execute(catalog, render) {
  const files = new Map();
  const png = new Map();
  const completed = Promise.withResolvers();
  const output = path.join(root, 'docs', 'database-design-39');
  const work = path.join(root, 'backend', 'target', 'schema39-lab', 'erd');
  const resources = {
    'node:fs': {
      readFileSync(name) {
        if (name === path.join(work, 'catalog.json')) return JSON.stringify(catalog);
        if (name === path.join(path.dirname(script), 'sql', 'table-map.json')) return JSON.stringify(mapping);
        throw new Error('Unexpected fixture read: ' + name);
      },
      mkdirSync(name) { assert.equal(name, output); },
      writeFileSync(name, content) {
        assert.ok(name.startsWith(output + path.sep) || name.startsWith(work + path.sep));
        files.set(path.basename(name), content);
        if (name.endsWith('manifest.json')) completed.resolve({ files, png });
      },
    },
    'node:path': path,
    '@viz-js/viz': { instance: async () => ({ renderFormats: render }) },
    sharp: (svg, inputOptions) => ({
      resize: ({ width }) => ({
        png: () => ({
          toFile: async (name) => {
            assert.match(svg.toString(), /<svg\b/);
            assert.equal(inputOptions.density, 120);
            assert.ok(width > 0 && width <= 7200);
            png.set(path.basename(name), width);
          },
        }),
      }),
    }),
  };
  vm.runInNewContext(fs.readFileSync(script, 'utf8'), {
    __dirname: path.dirname(script),
    require(name) {
      assert.ok(Object.hasOwn(resources, name), 'Unexpected module: ' + name);
      return resources[name];
    },
    Buffer,
    console: { log() {}, error: completed.reject },
    process: {},
  }, { filename: script });
  return completed.promise;
}

test('renders seven verified schema diagrams with grouped and detailed foreign keys', async () => {
  const base = process.env.GCMB_ERD_NODE_MODULES;
  assert.ok(base, 'Set GCMB_ERD_NODE_MODULES to a directory containing @viz-js/viz.');
  const renderModule = require(require.resolve('@viz-js/viz', { paths: [base] }));
  const viz = await renderModule.instance();
  const results = await execute(fixtureCatalog(), viz.renderFormats.bind(viz));
  const manifest = JSON.parse(results.files.get('manifest.json'));
  assert.equal(manifest.tables, 39);
  assert.equal(manifest.foreignKeys, 314);
  assert.equal(manifest.pages.length, 7);
  assert.equal(manifest.pages[1].edges, 314);
  assert.ok(manifest.pages.slice(2).some((page) => page.referenceTables > 0));
  assert.equal(results.png.size, 6);
  assert.match(results.files.get('gcmb-erd-39-full.dot'), /labeldistance=2/);
  assert.match(results.files.get('gcmb-erd-39.drawio'), /<diagram id="gcmb-erd-39-finance"/);
  assert.match(results.files.get('gcmb-erd-39.svg'), /<svg\b/);
});

test('rejects catalogs with an unexpected shape before attempting to render', async () => {
  const catalog = fixtureCatalog();
  delete catalog.tables.room;
  await assert.rejects(execute(catalog, () => assert.fail('Invalid catalog must not reach renderer')), {
    message: 'Expected verified 39-table schema',
  });
});

test('surfaces a rendering failure instead of recording an invalid manifest', async () => {
  await assert.rejects(execute(fixtureCatalog(), () => ({ status: 'failure', errors: ['fixture layout error'] })),
    /fixture layout error/);
});
