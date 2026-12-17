import { useEffect, useRef, useState } from 'react';

// Mỗi vai trò có một tuỳ chọn thu gọn thanh bên riêng trong trình duyệt.
function readCollapsed(audience) {
  try {
    return window.localStorage.getItem(`gcmb:${audience}:sidebar-collapsed`) === 'true';
  } catch {
    return false;
  }
}

export default function AppShell({
  audience,
  className = '',
  sidebarLabel,
  brand,
  roleLabel,
  renderNavigation,
  footer,
  renderTopbar,
  mainClassName = '',
  mainRef,
  mainKey,
  children,
}) {
  const [collapsed, setCollapsed] = useState(() => readCollapsed(audience));
  const [mobile, setMobile] = useState(() => window.matchMedia?.('(max-width: 900px)').matches || false);
  const [menuOpen, setMenuOpen] = useState(false);
  const shellRef = useRef(null);
  const closeRef = useRef(null);

  useEffect(() => {
    if (!window.matchMedia) return undefined;
    const query = window.matchMedia('(max-width: 900px)');
    const update = () => {
      setMobile(query.matches);
      if (!query.matches) setMenuOpen(false);
    };
    query.addEventListener('change', update);
    return () => query.removeEventListener('change', update);
  }, []);

  useEffect(() => {
    const viewport = window.visualViewport;
    if (!viewport) return undefined;
    const update = () => {
      shellRef.current?.style.setProperty('--gcmb-visual-height', `${viewport.height}px`);
      shellRef.current?.style.setProperty('--gcmb-visual-top', `${viewport.offsetTop}px`);
    };
    update();
    viewport.addEventListener('resize', update);
    viewport.addEventListener('scroll', update);
    return () => {
      viewport.removeEventListener('resize', update);
      viewport.removeEventListener('scroll', update);
    };
  }, []);

  useEffect(() => {
    if (!mobile || !menuOpen) return undefined;
    const previousOverflow = document.body.style.overflow;
    document.body.style.overflow = 'hidden';
    closeRef.current?.focus({ preventScroll: true });
    const onKeyDown = (event) => {
      if (event.key === 'Escape') {
        setMenuOpen(false);
        window.requestAnimationFrame(() => shellRef.current?.querySelector('.manager-sidebar-toggle')?.focus());
      } else if (event.key === 'Tab') {
        const focusable = [...(shellRef.current?.querySelectorAll('.gcmb-ui-app-shell__sidebar a[href], .gcmb-ui-app-shell__sidebar button:not(:disabled), .gcmb-ui-app-shell__sidebar [tabindex="0"]') || [])]
          .filter((element) => element.getClientRects().length > 0);
        if (!focusable.length) return;
        const first = focusable[0];
        const last = focusable[focusable.length - 1];
        if (event.shiftKey && (document.activeElement === first || !shellRef.current?.querySelector('.gcmb-ui-app-shell__sidebar')?.contains(document.activeElement))) {
          event.preventDefault();
          last.focus();
        } else if (!event.shiftKey && (document.activeElement === last || !shellRef.current?.querySelector('.gcmb-ui-app-shell__sidebar')?.contains(document.activeElement))) {
          event.preventDefault();
          first.focus();
        }
      }
    };
    window.addEventListener('keydown', onKeyDown);
    return () => {
      document.body.style.overflow = previousOverflow;
      window.removeEventListener('keydown', onKeyDown);
    };
  }, [mobile, menuOpen]);

  useEffect(() => {
    try {
      window.localStorage.setItem(`gcmb:${audience}:sidebar-collapsed`, String(collapsed));
    } catch {
      // Keep the preference for this session when browser storage is unavailable.
    }
  }, [audience, collapsed]);

  const closeMenu = () => {
    setMenuOpen(false);
    window.requestAnimationFrame(() => shellRef.current?.querySelector('.manager-sidebar-toggle')?.focus());
  };
  const sidebarExpanded = mobile ? menuOpen : !collapsed;

  return (
    <div ref={shellRef} className={`gcmb-ui-app-shell${!mobile && collapsed ? ' gcmb-ui-app-shell--collapsed' : ''}${menuOpen ? ' gcmb-ui-app-shell--menu-open' : ''} ${className}`.trim()}>
      {mobile && menuOpen && <button type="button" className="gcmb-ui-app-shell__backdrop" aria-label="Đóng thanh điều hướng" onClick={closeMenu} />}
      <aside id="app-sidebar" className="gcmb-ui-app-shell__sidebar" aria-label={sidebarLabel}
        role={mobile && menuOpen ? 'dialog' : undefined} aria-modal={mobile && menuOpen ? 'true' : undefined}
        onClick={(event) => {
          if (mobile && event.target.closest('nav button:not([aria-expanded]):not(:disabled), nav a, .gcmb-ui-app-shell__brand a')) closeMenu();
        }}>
        <button ref={closeRef} type="button" className="gcmb-ui-app-shell__close" aria-label="Đóng thanh điều hướng" onClick={closeMenu}>×</button>
        {brand && <div className="gcmb-ui-app-shell__brand">{brand}</div>}
        {roleLabel && <p className="gcmb-ui-app-shell__role">{roleLabel}</p>}
        {renderNavigation?.({ sidebarExpanded })}
        {footer && <div className="gcmb-ui-app-shell__footer">{footer}</div>}
      </aside>
      <div className="gcmb-ui-app-shell__workspace" inert={mobile && menuOpen ? true : undefined}>
        {renderTopbar?.({
          onToggleSidebar: () => mobile ? setMenuOpen((value) => !value) : setCollapsed((value) => !value),
          sidebarExpanded,
          mobileNavigation: mobile,
        })}
        <main
          id="main"
          ref={mainRef}
          key={mainKey}
          className={`gcmb-ui-app-shell__main ${mainClassName}`.trim()}
        >
          {children}
        </main>
      </div>
    </div>
  );
}
