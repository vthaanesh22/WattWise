/**
 * WattWiseCharts — lightweight, theme-aware responsive SVG charts with hover tooltips.
 * Uses only CSS variables and DOM SVG APIs (zero external dependencies).
 */
window.WattWiseCharts = (() => {
  const SVG_NS = 'http://www.w3.org/2000/svg';

  const el = (tag, attrs = {}, text) => {
    const node = document.createElementNS(SVG_NS, tag);
    for (const [k, v] of Object.entries(attrs)) {
      node.setAttribute(k, String(v));
    }
    if (text !== undefined) {
      node.textContent = text;
    }
    return node;
  };

  const renderEmpty = (container, message, ctaLabel, onCta) => {
    container.textContent = '';
    const box = document.createElement('div');
    box.className = 'chart-empty';
    const p = document.createElement('p');
    p.textContent = message;
    box.append(p);
    if (ctaLabel && typeof onCta === 'function') {
      const btn = document.createElement('button');
      btn.type = 'button';
      btn.className = 'secondary-btn';
      btn.textContent = ctaLabel;
      btn.addEventListener('click', onCta);
      box.append(btn);
    }
    container.append(box);
  };

  const attachTooltip = (container) => {
    const tip = document.createElement('div');
    tip.className = 'chart-tooltip';
    tip.hidden = true;
    container.append(tip);

    const show = (target, label, valueText) => {
      tip.textContent = '';
      const title = document.createElement('strong');
      title.textContent = label;
      const val = document.createElement('span');
      val.textContent = valueText;
      tip.append(title, val);
      tip.hidden = false;

      const cRect = container.getBoundingClientRect();
      const tRect = target.getBoundingClientRect();
      const left = Math.min(
        Math.max(8, tRect.left - cRect.left + tRect.width / 2 - tip.offsetWidth / 2),
        Math.max(8, cRect.width - tip.offsetWidth - 8)
      );
      const top = Math.max(6, tRect.top - cRect.top - tip.offsetHeight - 8);
      tip.style.left = `${left}px`;
      tip.style.top = `${top}px`;
    };

    const hide = () => {
      tip.hidden = true;
    };

    return { show, hide };
  };

  const renderLineChart = (container, { labels, values, unit = 'kWh', decimals = 2, color = 'var(--accent-blue)', emptyMessage, ctaLabel, onCta }) => {
    if (!labels || labels.length === 0 || !values || values.length === 0) {
      renderEmpty(container, emptyMessage || 'No data available.', ctaLabel, onCta);
      return;
    }

    container.textContent = '';
    const width = 620;
    const height = 250;
    const pad = { top: 20, right: 20, bottom: 36, left: 56 };
    const plotW = width - pad.left - pad.right;
    const plotH = height - pad.top - pad.bottom;

    const maxVal = Math.max(...values, 1);
    const niceMax = maxVal * 1.15;

    const svg = el('svg', {
      viewBox: `0 0 ${width} ${height}`,
      class: 'wattwise-svg-chart',
      role: 'img',
      'aria-label': `Line chart showing ${unit} across ${labels.length} periods`
    });

    const gradId = `grad-${Math.random().toString(36).slice(2, 8)}`;
    const defs = el('defs');
    const lg = el('linearGradient', { id: gradId, x1: '0', y1: '0', x2: '0', y2: '1' });
    lg.append(
      el('stop', { offset: '0%', 'stop-color': color, 'stop-opacity': '0.32' }),
      el('stop', { offset: '100%', 'stop-color': color, 'stop-opacity': '0.02' })
    );
    defs.append(lg);
    svg.append(defs);

    const gridSteps = 4;
    for (let i = 0; i <= gridSteps; i++) {
      const y = pad.top + (plotH * i) / gridSteps;
      const tickVal = niceMax * (1 - i / gridSteps);
      svg.append(el('line', {
        x1: pad.left, y1: y, x2: width - pad.right, y2: y,
        stroke: 'var(--chart-grid)', 'stroke-dasharray': '3 3', 'stroke-width': '1'
      }));
      svg.append(el('text', {
        x: pad.left - 8, y: y + 4,
        'text-anchor': 'end', fill: 'var(--text-muted)', 'font-size': '11'
      }, tickVal >= 100 ? Math.round(tickVal).toLocaleString('en-IN') : tickVal.toFixed(1)));
    }

    const points = values.map((val, idx) => {
      const x = labels.length === 1
        ? pad.left + plotW / 2
        : pad.left + (plotW * idx) / (labels.length - 1);
      const y = pad.top + plotH - (val / niceMax) * plotH;
      return { x, y, val, label: labels[idx] };
    });

    const linePath = points.map((p, i) => `${i === 0 ? 'M' : 'L'} ${p.x.toFixed(1)} ${p.y.toFixed(1)}`).join(' ');
    const areaPath = `${linePath} L ${points[points.length - 1].x.toFixed(1)} ${(pad.top + plotH).toFixed(1)} L ${points[0].x.toFixed(1)} ${(pad.top + plotH).toFixed(1)} Z`;

    svg.append(el('path', { d: areaPath, fill: `url(#${gradId})` }));
    svg.append(el('path', {
      d: linePath, fill: 'none', stroke: color, 'stroke-width': '2.8',
      'stroke-linecap': 'round', 'stroke-linejoin': 'round'
    }));

    container.append(svg);
    const tooltip = attachTooltip(container);

    points.forEach((p) => {
      svg.append(el('text', {
        x: p.x, y: height - 10,
        'text-anchor': 'middle', fill: 'var(--text-muted)', 'font-size': '11'
      }, p.label));

      const dot = el('circle', {
        cx: p.x, cy: p.y, r: '4.5',
        fill: color, stroke: 'var(--bg-surface)', 'stroke-width': '2',
        class: 'chart-point'
      });
      const hit = el('circle', {
        cx: p.x, cy: p.y, r: '12',
        fill: 'transparent', class: 'chart-hit'
      });

      const formatted = `${Number(p.val).toLocaleString('en-IN', { minimumFractionDigits: decimals, maximumFractionDigits: decimals })} ${unit}`;
      const showTip = () => {
        dot.setAttribute('r', '6.5');
        tooltip.show(dot, p.label, formatted);
      };
      const hideTip = () => {
        dot.setAttribute('r', '4.5');
        tooltip.hide();
      };
      hit.addEventListener('mouseenter', showTip);
      hit.addEventListener('mouseleave', hideTip);
      hit.addEventListener('click', showTip);

      svg.append(dot, hit);
    });
  };

  const renderBarChart = (container, { items, unit = 'kWh', palette, emptyMessage, ctaLabel, onCta }) => {
    if (!items || items.length === 0) {
      renderEmpty(container, emptyMessage || 'No data available.', ctaLabel, onCta);
      return;
    }

    container.textContent = '';
    const colors = palette || [
      'var(--accent-blue)',
      'var(--accent-emerald)',
      'var(--accent-purple)',
      'var(--accent-orange)'
    ];
    const width = 620;
    const height = 250;
    const pad = { top: 20, right: 16, bottom: 44, left: 56 };
    const plotW = width - pad.left - pad.right;
    const plotH = height - pad.top - pad.bottom;

    const maxVal = Math.max(...items.map((it) => it.value), 0.1) * 1.18;

    const svg = el('svg', {
      viewBox: `0 0 ${width} ${height}`,
      class: 'wattwise-svg-chart',
      role: 'img',
      'aria-label': `Bar chart comparing ${items.length} items in ${unit}`
    });

    for (let i = 0; i <= 4; i++) {
      const y = pad.top + (plotH * i) / 4;
      const tickVal = maxVal * (1 - i / 4);
      svg.append(el('line', {
        x1: pad.left, y1: y, x2: width - pad.right, y2: y,
        stroke: 'var(--chart-grid)', 'stroke-dasharray': '3 3', 'stroke-width': '1'
      }));
      svg.append(el('text', {
        x: pad.left - 8, y: y + 4,
        'text-anchor': 'end', fill: 'var(--text-muted)', 'font-size': '11'
      }, tickVal >= 100 ? Math.round(tickVal).toLocaleString('en-IN') : tickVal.toFixed(1)));
    }

    container.append(svg);
    const tooltip = attachTooltip(container);

    const slotW = plotW / items.length;
    const barW = Math.min(54, Math.max(18, slotW * 0.56));

    items.forEach((item, idx) => {
      const barH = Math.max(2, (item.value / maxVal) * plotH);
      const x = pad.left + idx * slotW + (slotW - barW) / 2;
      const y = pad.top + plotH - barH;
      const fill = item.color || colors[idx % colors.length];

      const rect = el('rect', {
        x, y, width: barW, height: barH, rx: '6',
        fill, class: 'chart-bar'
      });

      const shortLabel = item.label.length > 11 ? `${item.label.slice(0, 10)}…` : item.label;
      svg.append(el('text', {
        x: x + barW / 2, y: height - 14,
        'text-anchor': 'middle', fill: 'var(--text-muted)', 'font-size': '11'
      }, shortLabel));

      const formatted = item.formattedValue || `${Number(item.value).toLocaleString('en-IN', { maximumFractionDigits: 3 })} ${unit}`;
      const showBarTip = () => {
        rect.setAttribute('opacity', '0.85');
        tooltip.show(rect, item.label, formatted);
      };
      const hideBarTip = () => {
        rect.setAttribute('opacity', '1');
        tooltip.hide();
      };
      rect.addEventListener('mouseenter', showBarTip);
      rect.addEventListener('mouseleave', hideBarTip);
      rect.addEventListener('click', showBarTip);

      svg.append(rect);
    });
  };

  const renderDonutChart = (container, { items, centerLabel, centerValue, unit = 'kWh', decimals = 3, emptyMessage }) => {
    if (!items || items.length === 0 || items.every((i) => i.value <= 0)) {
      renderEmpty(container, emptyMessage || 'No positive consumption data to chart.');
      return;
    }

    container.textContent = '';
    const colors = [
      'var(--accent-blue)',
      'var(--accent-emerald)',
      'var(--accent-purple)',
      'var(--accent-orange)',
      '#06b6d4',
      '#ec4899'
    ];

    const wrap = document.createElement('div');
    wrap.className = 'donut-layout';

    const size = 210;
    const cx = size / 2;
    const cy = size / 2;
    const r = 74;
    const strokeW = 24;
    const circumference = 2 * Math.PI * r;
    const total = items.reduce((acc, it) => acc + it.value, 0);

    const svg = el('svg', {
      viewBox: `0 0 ${size} ${size}`,
      class: 'wattwise-donut-svg',
      role: 'img',
      'aria-label': 'Energy distribution donut chart'
    });

    svg.append(el('circle', {
      cx, cy, r, fill: 'none', stroke: 'var(--chart-grid)', 'stroke-width': strokeW
    }));

    let offset = 0;
    const legend = document.createElement('ul');
    legend.className = 'donut-legend';

    items.forEach((item, idx) => {
      if (item.value <= 0) return;
      const pct = (item.value / total) * 100;
      const segLen = (item.value / total) * circumference;
      const color = colors[idx % colors.length];

      svg.append(el('circle', {
        cx, cy, r, fill: 'none',
        stroke: color,
        'stroke-width': strokeW,
        'stroke-dasharray': `${segLen} ${circumference}`,
        'stroke-dashoffset': -offset,
        transform: `rotate(-90 ${cx} ${cy})`
      }));

      offset += segLen;

      const li = document.createElement('li');
      const dot = document.createElement('span');
      dot.className = 'legend-dot';
      dot.style.backgroundColor = color;
      const nameSpan = document.createElement('span');
      nameSpan.className = 'legend-name';
      nameSpan.textContent = item.label;
      const valSpan = document.createElement('strong');
      valSpan.className = 'legend-val';
      valSpan.textContent = `${pct.toFixed(1)}% (${Number(item.value).toLocaleString('en-IN', { minimumFractionDigits: decimals, maximumFractionDigits: decimals })} ${unit})`;
      li.append(dot, nameSpan, valSpan);
      legend.append(li);
    });

    svg.append(
      el('text', {
        x: cx, y: cy - 6, 'text-anchor': 'middle',
        fill: 'var(--text-muted)', 'font-size': '11'
      }, centerLabel || 'Total'),
      el('text', {
        x: cx, y: cy + 14, 'text-anchor': 'middle',
        fill: 'var(--text)', 'font-size': '13.5', 'font-weight': '700'
      }, centerValue || `${total.toFixed(decimals)} ${unit}`)
    );

    wrap.append(svg, legend);
    container.append(wrap);
  };

  return {
    renderLineChart,
    renderBarChart,
    renderDonutChart
  };
})();
