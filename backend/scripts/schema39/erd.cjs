// Render the verified physical catalog using the bundled @viz-js/viz and sharp packages.
const fs = require('node:fs');
const path = require('node:path');
const { instance } = require('@viz-js/viz');
const sharp = require('sharp');

const root = path.resolve(__dirname, '../../..');
const work = path.join(root, 'backend/target/schema39-lab/erd');
const output = path.join(root, 'docs/database-design-39');
const catalog = JSON.parse(fs.readFileSync(path.join(work, 'catalog.json'), 'utf8'));
const mapping = JSON.parse(fs.readFileSync(path.join(__dirname, 'sql/table-map.json'), 'utf8'));
const tables = catalog.tables;
const foreignKeys = Object.entries(tables).flatMap(([source, table]) => table.constraints
  .filter(key => key.kind === 'f').map(key => ({ source, target: key.reference, ...key })));

const groups = [
  { id: 'administration', name: 'Quản trị và cấu hình', color: '#2D628C', fill: '#EDF5FC', tables:
    'administration_records user_account branch_manager_assignment room'.split(' ') },
  { id: 'booking', name: 'Booking, cọc và thanh toán', color: '#A35F23', fill: '#FFF4E7', tables:
    'booking_records booking room_allocation booking_charge deposit deposit_entry payment'.split(' ') },
  { id: 'inventory', name: 'F&B, kho và thiết bị', color: '#20735E', fill: '#EAF7F0', tables:
    'inventory_records fb_order order_line stock_balance stock_movement'.split(' ') },
  { id: 'workforce', name: 'Nhân sự và tiền lương', color: '#73539C', fill: '#F4EEFB', tables:
    'workforce_records employee employee_assignment employee_pay_rate scheduled_shift shift_assignment attendance_period attendance attendance_issue payroll_period'.split(' ') },
  { id: 'finance', name: 'Quỹ và sổ kế toán', color: '#A64A60', fill: '#FDEFF2', tables:
    'finance_records financial_account bank_transaction financial_period financial_transaction financial_entry business_adjustment daily_cash_closing cash_closing_report cash_closing_handover cash_drawer_funding shift_cash_dispatch shift_cash_handover'.split(' ') },
];
const owners = Object.fromEntries(groups.flatMap(group => group.tables.map(name => [name, group])));
const recordTypes = Object.fromEntries(Object.keys(tables).map(name => [name,
  Object.entries(mapping).filter(([, target]) => target.storage === name).map(([logical]) => logical)]));

function escape(value) {
  return String(value).replaceAll('&', '&amp;').replaceAll('<', '&lt;').replaceAll('>', '&gt;')
    .replaceAll('"', '&quot;');
}

function indexColumns(index) {
  if (index.expressions) return [];
  const match = index.definition.match(/USING [a-z_]+ \(([^)]+)\)/i);
  return match ? match[1].split(',').map(name => name.trim().split(/\s+/)[0].replaceAll('"', '')) : [];
}

function flags(name, column) {
  const table = tables[name];
  const keys = table.constraints.filter(key => key.columns.includes(column));
  const result = [];
  if (keys.some(key => key.kind === 'p')) result.push('PK');
  if (table.indexes.some(index => index.unique && indexColumns(index).includes(column))) result.push('UK');
  if (keys.some(key => key.kind === 'f')) result.push('FK');
  return result.filter(flag => flag !== 'UK' || !result.includes('PK')).join('/');
}

function shortType(value) {
  return value.replace('timestamp with time zone', 'timestamptz').replace('character varying', 'varchar')
    .replace('timestamp without time zone', 'timestamp');
}

function rowsFor(name, detail, external) {
  const table = tables[name];
  if (external) return [{ text: 'Bảng tham chiếu', key: '' }];
  if (detail) return table.columns.map(column => ({
    key: column.name,
    text: `${flags(name, column.name).padEnd(8)} ${column.name}  ${shortType(column.type)}${column.required ? '  NN' : ''}`,
  }));
  const primary = table.constraints.find(key => key.kind === 'p');
  if (recordTypes[name].length > 1) {
    return [
      { text: `${recordTypes[name].length} loại bản ghi · ${table.columns.length} cột`, key: '' },
      { text: 'UK riêng cho từng loại bản ghi', key: '' },
    ];
  }
  return [
    { text: primary ? `PK  ${primary.columns.join(', ')}` : 'Khóa theo chỉ mục duy nhất', key: '' },
    { text: `${table.columns.length} cột · ${foreignKeys.filter(key => key.source === name).length} FK`, key: '' },
  ];
}

function label(name, detail, external, overview = false) {
  const group = owners[name];
  const body = rowsFor(name, detail, external).map((row, index) =>
    `<TR><TD PORT="c${index}" ALIGN="LEFT" BGCOLOR="${index % 2 ? '#F5F7FA' : '#FFFFFF'}" HEIGHT="20">`
    + `<FONT FACE="${detail ? 'Consolas' : 'Arial'}" POINT-SIZE="${detail ? 11 : 12}">${escape(row.text)}</FONT></TD></TR>`).join('');
  const heading = overview && recordTypes[name].length > 1
    ? `<TR><TD BGCOLOR="${group.color}" ALIGN="LEFT"><FONT COLOR="#FFFFFF" FACE="Arial" POINT-SIZE="11">${escape(group.name)}</FONT></TD></TR>` : '';
  return `<TABLE BORDER="1" COLOR="${external ? '#A8B0BA' : group.color}" CELLBORDER="0" CELLSPACING="0" CELLPADDING="7">${heading}`
    + `<TR><TD BGCOLOR="${external ? '#738191' : group.color}" ALIGN="LEFT" HEIGHT="30">`
    + `<FONT COLOR="#FFFFFF" FACE="Arial" POINT-SIZE="14"><B>${escape(name)}</B></FONT></TD></TR>${body}</TABLE>`;
}

function edgeTooltip(edge) {
  return `${edge.source}.${edge.name}\n${edge.definition}`;
}

function cardinality(edge) {
  const table = tables[edge.source];
  const optional = edge.columns.some(name => !table.columns.find(column => column.name === name).required);
  const sourceUnique = table.indexes.some(index => index.unique && !index.definition.includes(' WHERE ')
    && indexColumns(index).length > 0 && indexColumns(index).every(name => edge.columns.includes(name)));
  return { source: sourceUnique ? '0..1' : '0..N', target: optional ? '0..1' : '1' };
}

function aggregate(keys) {
  const combined = new Map();
  for (const key of keys) {
    const id = `${key.source}|${key.target}`;
    const edge = combined.get(id) || { source: key.source, target: key.target, keys: [] };
    edge.keys.push(key);
    combined.set(id, edge);
  }
  return [...combined.values()];
}

function diagram(name, names, { detail = false, external = [], keys = foreignKeys, overview = false } = {}) {
  const edges = detail ? keys : aggregate(keys);
  const externalSet = new Set(external);
  const graph = [
    'digraph GCMB {',
    `graph [rankdir=LR, bgcolor="white", compound=true, newrank=true, nodesep=0.40, ranksep=1.1, pad=0.5, splines=spline, ${overview ? 'overlap=true,' : ''} outputorder=edgesfirst, fontname="Arial", fontsize=26, labelloc=t];`,
    'node [shape=plain, fontname="Arial"];',
    'edge [color="#A5B0BC", penwidth=0.9, arrowsize=0.6, fontname="Arial", fontsize=10, fontcolor="#607083"];',
    `label=${JSON.stringify(name + '\n' + (overview
      ? '39 bảng vật lý · 314 FK · Đường nối gộp theo cặp bảng · Mũi tên FK → khóa tham chiếu'
      : detail ? `${names.length} bảng · ${keys.length} FK · PK khóa chính · UK khóa duy nhất · FK khóa ngoại · NN bắt buộc`
        : `${names.length} bảng trong nhóm · ${keys.length} FK xuất phát từ nhóm · Thẻ xám là bảng tham chiếu`))};`,
  ];
  for (const group of groups) {
    const own = group.tables.filter(table => names.includes(table));
    if (!own.length) continue;
    graph.push(`subgraph cluster_${group.id} { label=${JSON.stringify(overview ? '' : group.name + ` · ${own.length} bảng`)};`
      + ` color="${group.color}55"; style="rounded,filled"; fillcolor="${group.fill}"; fontsize=17; penwidth=1; margin=22;`);
    for (const table of own) {
      const groupIndex = groups.indexOf(group);
      const index = own.indexOf(table);
      const column = groupIndex < 3 ? groupIndex : groupIndex === 3 ? 3 + Math.floor(index / 5) : 5 + Math.floor(index / 7);
      const row = index % (groupIndex === 3 ? 5 : groupIndex === 4 ? 7 : own.length);
      const position = overview ? `pos="${column * 5.4},${-row * 1.8}!", pin=true, ` : '';
      graph.push(`${table} [${position}label=<${label(table, detail, false, overview)}>, tooltip=${JSON.stringify(recordTypes[table].join(', '))}];`);
    }
    graph.push('}');
  }
  for (const table of external) graph.push(`${table} [label=<${label(table, false, true)}>];`);
  edges.forEach((edge, index) => {
    const cross = owners[edge.source].id !== owners[edge.target].id;
    const tooltip = detail ? edgeTooltip(edge) : edge.keys.map(edgeTooltip).join('\n\n');
    const attributes = [`id="relation-${index}"`, `tooltip=${JSON.stringify(tooltip)}`,
      `color="${cross ? '#A5B0BC' : owners[edge.source].color + 'CC'}"`];
    if (detail) {
      const sourceIndex = tables[edge.source].columns.findIndex(column => column.name === edge.columns[0]);
      const targetIndex = tables[edge.target].columns.findIndex(column => column.name === edge.ref_columns[0]);
      attributes.push(`tailport="c${sourceIndex}:e"`);
      if (!externalSet.has(edge.target)) attributes.push(`headport="c${targetIndex}:w"`);
      const card = cardinality(edge);
      attributes.push(`taillabel="${card.source}"`, `headlabel="${card.target}"`, 'labeldistance=2');
    } else if (edge.keys.length > 1) {
      attributes.push(`label="${edge.keys.length} FK"`);
    }
    graph.push(`${edge.source} -> ${edge.target} [${attributes.join(', ')}];`);
  });
  graph.push('}');
  return { dot: graph.join('\n'), edges, detail, names, external, overview };
}

function drawioPage(id, title, model, layout) {
  const bounds = layout.bb.split(',').map(Number);
  const height = bounds[3];
  const coordinates = value => value.split(',').map(Number);
  const nodes = layout.objects.filter(object => Object.hasOwn(tables, object.name));
  const cells = [
    '<mxCell id="0"/><mxCell id="1" parent="0"/>',
    `<mxCell id="title" value="${escape(title)}" vertex="1" parent="1" style="text;align=left;fontSize=25;fontStyle=1;fontColor=#21374D;"><mxGeometry x="25" y="20" width="1500" height="40" as="geometry"/></mxCell>`,
  ];
  for (const edge of layout.edges || []) {
    const from = layout.objects.find(object => object._gvid === edge.tail).name;
    const to = layout.objects.find(object => object._gvid === edge.head).name;
    const relation = model.edges.find((item, index) => edge.id === `relation-${index}`);
    if (!relation) throw new Error(`Missing edge ${edge.id}`);
    const points = edge._draw_?.find(operation => operation.op === 'b')?.points || [];
    const note = model.detail ? edgeTooltip(relation) : relation.keys.map(edgeTooltip).join('\n\n');
    const card = model.detail ? cardinality(relation) : null;
    const sourceMarker = card?.source === '0..1' ? 'ERzeroToOne' : 'ERzeroToMany';
    const markers = model.detail ? `startArrow=${sourceMarker};endArrow=${card.target === '1' ? 'ERmandOne' : 'ERzeroToOne'};startFill=0;endFill=0;` : 'endArrow=open;endFill=0;';
    const caption = model.detail || relation.keys.length === 1 ? '' : `${relation.keys.length} FK`;
    const style = `curved=1;rounded=1;strokeColor=#8B99A9;strokeWidth=1;${markers}fontSize=10;labelBackgroundColor=#FFFFFF;`;
    const geometry = points.slice(1, -1).map(([x, y]) => `<mxPoint x="${x}" y="${height - y + 80}"/>`).join('');
    cells.push(`<object id="${edge.id}" label="${escape(caption)}" tooltip="${escape(note)}"><mxCell edge="1" parent="1" source="table-${from}" target="table-${to}" style="${style}"><mxGeometry relative="1" as="geometry"><Array as="points">${geometry}</Array></mxGeometry></mxCell></object>`);
  }
  for (const node of nodes) {
    const [cx, cy] = coordinates(node.pos);
    const width = Number(node.width) * 72;
    const nodeHeight = Number(node.height) * 72;
    const html = label(node.name, model.detail && !model.external.includes(node.name), model.external.includes(node.name), model.overview);
    const notes = [node.name, ...recordTypes[node.name], ...tables[node.name].constraints.map(key => `${key.name} ${key.definition}`)].join('\n');
    cells.push(`<object id="table-${node.name}" label="${escape(html)}" tooltip="${escape(notes)}"><mxCell vertex="1" parent="1" style="html=1;whiteSpace=wrap;overflow=fill;fillColor=none;strokeColor=none;align=left;verticalAlign=top;"><mxGeometry x="${cx - width / 2}" y="${height - cy - nodeHeight / 2 + 80}" width="${width}" height="${nodeHeight}" as="geometry"/></mxCell></object>`);
  }
  return `<diagram id="${id}" name="${escape(title)}"><mxGraphModel grid="1" gridSize="10" page="1" pageScale="1" pageWidth="${Math.ceil(bounds[2] + 50)}" pageHeight="${Math.ceil(height + 130)}"><root>${cells.join('\n')}</root></mxGraphModel></diagram>`;
}

async function main() {
  const listed = groups.flatMap(group => group.tables);
  if (new Set(listed).size !== 39 || listed.length !== 39 || Object.keys(tables).length !== 39
    || foreignKeys.length !== 314 || listed.some(name => !tables[name])) throw new Error('Expected verified 39-table schema');
  fs.mkdirSync(output, { recursive: true });
  const viz = await instance();
  const pages = [];
  const overview = diagram('GCMB · ERD 39 bảng', listed, { overview: true });
  const full = diagram('GCMB · ERD chi tiết 39 bảng', listed, { detail: true });
  const models = [
    { file: 'gcmb-erd-39', title: 'Tổng quan 39 bảng', model: overview, png: true },
    { file: 'gcmb-erd-39-full', title: 'Chi tiết đủ 39 bảng', model: full, png: false },
    ...groups.map(group => {
      const keys = foreignKeys.filter(key => group.tables.includes(key.source));
      const external = [...new Set(keys.map(key => key.target).filter(name => !group.tables.includes(name)))];
      return { file: `gcmb-erd-39-${group.id}`, title: group.name,
        model: diagram('GCMB · ' + group.name, group.tables, { external, keys }), png: true };
    }),
  ];
  const manifest = { tables: listed.length, columns: Object.values(tables).reduce((sum, table) => sum + table.columns.length, 0),
    foreignKeys: foreignKeys.length, overviewEdges: overview.edges.length, viewsExcluded: Object.keys(catalog.views).length, pages: [] };
  for (const item of models) {
    const result = viz.renderFormats(item.model.dot, ['svg', 'json'], { engine: item.model.overview ? 'neato' : 'dot' });
    if (result.status !== 'success') throw new Error(JSON.stringify(result.errors));
    const svg = result.output.svg;
    const layout = JSON.parse(result.output.json);
    const nodes = layout.objects.filter(object => Object.hasOwn(tables, object.name));
    if (nodes.length !== item.model.names.length + item.model.external.length
      || (layout.edges || []).length !== item.model.edges.length) throw new Error(`Graph count mismatch on ${item.file}`);
    fs.writeFileSync(path.join(output, item.file + '.svg'), svg);
    fs.writeFileSync(path.join(work, item.file + '.dot'), item.model.dot);
    if (item.png) {
      const width = Math.min(7200, Math.ceil(Number(layout.bb.split(',')[2]) * 1.5));
      await sharp(Buffer.from(svg), { density: 120, limitInputPixels: 180_000_000 })
        .resize({ width }).png().toFile(path.join(output, item.file + '.png'));
    }
    pages.push(drawioPage(item.file, item.title, item.model, layout));
    manifest.pages.push({ name: item.title, file: item.file, nodes: nodes.length, edges: item.model.edges.length,
      internalTables: item.model.names.length, referenceTables: item.model.external.length, bounds: layout.bb });
    console.log(item.file, nodes.length, 'nodes', item.model.edges.length, 'edges', layout.bb);
  }
  fs.writeFileSync(path.join(output, 'gcmb-erd-39.drawio'),
    `<?xml version="1.0" encoding="UTF-8"?>\n<mxfile host="app.diagrams.net" agent="Codex" type="device">${pages.join('\n')}</mxfile>\n`);
  fs.writeFileSync(path.join(work, 'manifest.json'), JSON.stringify(manifest, null, 2) + '\n');
  console.log('ERD verified', JSON.stringify(manifest));
}

main().catch(error => { console.error(error); process.exitCode = 1; });
