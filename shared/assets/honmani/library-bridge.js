/*
 * Honmani library bridge, injected at document start into the ッツ Ebook Reader (ttu) WebView.
 *
 * Honmani's native library keeps the book files; ttu renders books from its own IndexedDB
 * ("books" database, "data" store keyed by id, unique by title). The app calls these functions
 * with evaluateJavascript, and they answer through the `honmani` message channel:
 *
 *   honmaniLibrary.ensure({ requestId, ttuId, ttuTitle, url, fileName, keepIds, titleSuffix })
 *     Makes sure ttu has the book. If ttu still holds ttuId under ttuTitle, answers at once;
 *     otherwise fetches url (served by the app from the library) and imports it through ttu's own
 *     import input on its book list, so ttu parses and stores it as if the user had picked it.
 *     ttu replaces a book of the same title under the old id, so a book whose title one of the
 *     ttu ids in keepIds (other library books') already holds is stored as a new book instead,
 *     under its title plus titleSuffix: both keep their own text and reading position.
 *     → { type: 'library.ready', requestId, id, title } or { type: 'library.failed', requestId, message }
 *   honmaniLibrary.remove({ requestId, ttuId })
 *     Deletes the book and its bookmark from ttu. → { type: 'library.removed', requestId }
 *   honmaniLibrary.resetProgress({ requestId, ttuId })
 *     Deletes ttu's bookmark for the book, so it opens at the start. → { type: 'library.reset', requestId }
 *   honmaniLibrary.bookmark({ requestId, ttuId })
 *     → { type: 'library.bookmark', requestId, characters, modified }: the reading position ttu
 *     saved for the book (characters before it, when it was saved in ms); characters null if none.
 *   honmaniLibrary.setBookmark({ requestId, ttuId, characters, progress, modified })
 *     Saves a reading position for the book (from progress sync or a backup), which ttu opens it
 *     at. modified (ms) is when it was read, for a later sync to compare; now if not given.
 *     → { type: 'library.bookmarkSet', requestId }
 *   honmaniLibrary.progress()
 *     → { type: 'library.progress', books: [{ id, progress, characters }] }, progress 0..1 and
 *     the characters read up to the reading position (exploredCharCount), from ttu's bookmarks.
 *   honmaniLibrary.open({ ttuId })
 *     Opens the book inside the running page, as ttu's own book list does: a link click that
 *     ttu's router handles. A full page load instead kept the previous page (ttu's grey book
 *     list) on screen until the book page drew something, and showed through when the app
 *     uncovered the reader. If the router doesn't take the click, the browser follows the link.
 *   honmaniLibrary.navigate({ path })
 *     Shows another ttu page (its settings, say) the same way, without a page load.
 *
 * ttu's import gives no result to its caller, so this script watches IndexedDB writes (put and
 * add) to the "data" store while an import is pending (to learn the new id and title), and ttu's
 * "Error importing …" console errors (to report failures).
 */
(() => {
  'use strict';

  if (window.honmaniLibrary) return;

  const { toFraction } = window.honmaniText;
  const DB_NAME = 'books';
  const IMPORT_INPUT = 'input[type="file"][accept^="application/epub+zip"]';
  const INPUT_WAIT_MS = 15000;
  const IMPORT_TIMEOUT_MS = 180000;
  /** Reading a book file from app storage; a hung read would hold up every later command. */
  const FETCH_TIMEOUT_MS = 60000;

  function post(message) {
    if (window.honmani) window.honmani.postMessage(JSON.stringify(message));
  }

  /** Opens ttu's database; never creates it (ttu must create it with its own schema). */
  function openDb() {
    return new Promise((resolve, reject) => {
      const request = indexedDB.open(DB_NAME);
      request.onupgradeneeded = () => request.transaction.abort();
      request.onsuccess = () => {
        const db = request.result;
        db.onversionchange = () => db.close();
        resolve(db);
      };
      request.onerror = () => reject(new Error('ttu has no book database yet'));
    });
  }

  function done(request) {
    return new Promise((resolve, reject) => {
      request.onsuccess = () => resolve(request.result);
      request.onerror = () => reject(request.error);
    });
  }

  function committed(transaction) {
    return new Promise((resolve, reject) => {
      transaction.oncomplete = () => resolve();
      transaction.onerror = () => reject(transaction.error);
      transaction.onabort = () => reject(transaction.error || new Error('Aborted'));
    });
  }

  async function withDb(work) {
    const db = await openDb();
    try {
      return await work(db);
    } finally {
      db.close();
    }
  }

  /** Whether ttu holds a book with this id and title. */
  async function hasBook(id, title) {
    if (typeof id !== 'number' || typeof title !== 'string') return false;
    try {
      return await withDb(async (db) => {
        if (!db.objectStoreNames.contains('data')) return false;
        // Every book with that title: two editions may share one.
        const index = db.transaction('data').objectStore('data').index('title');
        return (await done(index.getAllKeys(title))).includes(id);
      });
    } catch (error) {
      return false;
    }
  }

  // --- Watching ttu's import -------------------------------------------------------------------

  /** The import in progress: { since, resolve, reject }. */
  let pendingImport = null;

  /** Wraps IDBObjectStore's put and add, which ttu uses to store an updated or a new book. */
  function watchDataWrites() {
    const originalAdd = IDBObjectStore.prototype.add;
    for (const method of ['put', 'add']) {
      const original = IDBObjectStore.prototype[method];
      IDBObjectStore.prototype[method] = function (value, ...rest) {
        const pending = pendingImport;
        const ours =
          pending &&
          this.name === 'data' &&
          value &&
          typeof value.title === 'string' &&
          typeof value.elementHtml === 'string' &&
          (value.lastBookModified || 0) >= pending.since;
        let request;
        if (ours && pending.keepIds.includes(value.id) && pending.titleSuffix) {
          // ttu found another library book under this title and would overwrite it: store a new row.
          const { id, ...renamed } = value;
          renamed.title = value.title + pending.titleSuffix;
          value = renamed;
          request = originalAdd.call(this, value);
        } else {
          request = original.call(this, value, ...rest);
        }
        if (ours) {
          const title = value.title;
          const transaction = this.transaction;
          request.addEventListener('success', () => {
            const id = request.result;
            transaction.addEventListener('complete', () => pending.resolve({ id, title }));
          });
          // A write ttu's own error handling does not report (e.g. the new title is taken too):
          // fail now instead of waiting out the import timeout.
          request.addEventListener('error', () => {
            if (pendingImport !== pending) return;
            const reason = request.error && request.error.name;
            pending.reject(new Error(`Error importing: ttu could not store the book (${reason || 'unknown error'})`));
          });
          // The transaction can still fail after the write (e.g. storage full when it commits).
          transaction.addEventListener('abort', () => {
            if (pendingImport !== pending) return;
            const reason = transaction.error && transaction.error.name;
            pending.reject(new Error(`Error importing: ttu could not store the book (${reason || 'aborted'})`));
          });
        }
        return request;
      };
    }
  }

  function watchImportErrors() {
    const original = console.error;
    console.error = function (...args) {
      const text = args.map(String).join(' ');
      if (pendingImport && text.startsWith('Error importing')) {
        pendingImport.reject(new Error(text));
      }
      return original.apply(this, args);
    };
  }

  function waitForElement(selector, timeoutMs) {
    return new Promise((resolve, reject) => {
      const deadline = Date.now() + timeoutMs;
      const check = () => {
        const element = document.querySelector(selector);
        if (element) resolve(element);
        else if (Date.now() > deadline) reject(new Error('ttu’s book list is not ready'));
        else setTimeout(check, 100);
      };
      check();
    });
  }

  async function importBook(url, fileName, keepIds, titleSuffix) {
    const abort = new AbortController();
    const fetchTimer = setTimeout(() => abort.abort(), FETCH_TIMEOUT_MS);
    let file;
    try {
      const response = await fetch(url, { signal: abort.signal });
      if (!response.ok) throw new Error(`The book file is missing (${response.status})`);
      file = new File([await response.blob()], fileName);
    } catch (error) {
      if (abort.signal.aborted) throw new Error('The book file could not be read in time');
      throw error;
    } finally {
      clearTimeout(fetchTimer);
    }
    // The import needs ttu's book list. A parked book nobody sees makes room for it; one being
    // read never does (the import then fails after a while, as without a book list).
    if (window.__honmaniParked && !document.querySelector(IMPORT_INPUT)) {
      navigate({ path: '/manage' });
    }
    const input = await waitForElement(IMPORT_INPUT, INPUT_WAIT_MS);

    return new Promise((resolve, reject) => {
      const timer = setTimeout(() => finish(new Error('ttu did not finish importing the book')), IMPORT_TIMEOUT_MS);
      const finish = (error, result) => {
        clearTimeout(timer);
        pendingImport = null;
        if (error) reject(error);
        else resolve(result);
      };
      pendingImport = {
        since: Date.now(),
        keepIds,
        titleSuffix,
        resolve: (result) => finish(null, result),
        reject: (error) => finish(error),
      };
      const files = new DataTransfer();
      files.items.add(file);
      input.files = files.files;
      input.dispatchEvent(new Event('change'));
    });
  }

  // --- Commands --------------------------------------------------------------------------------

  /** Commands run one at a time: ttu imports one book at a time. */
  let queue = Promise.resolve();
  function enqueue(work) {
    queue = queue.then(work, work);
  }

  function ensure({ requestId, ttuId, ttuTitle, url, fileName, keepIds, titleSuffix }) {
    enqueue(async () => {
      try {
        if (await hasBook(ttuId, ttuTitle)) {
          post({ type: 'library.ready', requestId, id: ttuId, title: ttuTitle });
          return;
        }
        const { id, title } = await importBook(
          url,
          fileName,
          Array.isArray(keepIds) ? keepIds : [],
          typeof titleSuffix === 'string' ? titleSuffix : '',
        );
        window.dispatchEvent(new CustomEvent('honmani-book-invalidated', { detail: { ttuId: id } }));
        post({ type: 'library.ready', requestId, id, title, imported: true });
      } catch (error) {
        post({ type: 'library.failed', requestId, message: String((error && error.message) || error) });
      }
    });
  }

  function remove({ requestId, ttuId }) {
    enqueue(async () => {
      try {
        await withDb(async (db) => {
          const stores = ['data', 'bookmark', 'lastItem'].filter((name) => db.objectStoreNames.contains(name));
          const transaction = db.transaction(stores, 'readwrite');
          transaction.objectStore('data').delete(ttuId);
          if (stores.includes('bookmark')) transaction.objectStore('bookmark').delete(ttuId);
          if (stores.includes('lastItem')) {
            const lastItem = transaction.objectStore('lastItem');
            const cursorRequest = lastItem.openCursor();
            cursorRequest.onsuccess = () => {
              const cursor = cursorRequest.result;
              if (!cursor) return;
              if (cursor.value && cursor.value.dataId === ttuId) cursor.delete();
              cursor.continue();
            };
          }
          await committed(transaction);
        });
      } catch (error) {
        // Nothing to delete when ttu has no database or no such book.
      }
      window.dispatchEvent(new CustomEvent('honmani-book-invalidated', { detail: { ttuId } }));
      post({ type: 'library.removed', requestId });
    });
  }

  function resetProgress({ requestId, ttuId }) {
    enqueue(async () => {
      try {
        await withDb(async (db) => {
          if (!db.objectStoreNames.contains('bookmark')) return;
          const transaction = db.transaction('bookmark', 'readwrite');
          transaction.objectStore('bookmark').delete(ttuId);
          await committed(transaction);
        });
      } catch (error) {
        // No database or no bookmark: nothing to reset.
      }
      post({ type: 'library.reset', requestId });
    });
  }

  function bookmark({ requestId, ttuId }) {
    enqueue(async () => {
      let found = null;
      try {
        found = await withDb(async (db) => {
          if (!db.objectStoreNames.contains('bookmark')) return null;
          return (await done(db.transaction('bookmark').objectStore('bookmark').get(ttuId))) || null;
        });
      } catch (error) {
        // No database yet: no bookmark.
      }
      const characters = found && Number.isFinite(found.exploredCharCount) ? Math.max(0, found.exploredCharCount) : null;
      const modified = found && Number.isFinite(found.lastBookmarkModified) ? found.lastBookmarkModified : 0;
      post({ type: 'library.bookmark', requestId, characters, modified });
    });
  }

  /** The last place ttu opens a page at: before the last paragraph's text. Within it, it scrolls past the end. */
  function lastPlace(book) {
    const blocks = String(book.elementHtml || '').slice(-50000).replace(/<rt\b[\s\S]*?<\/rt>/g, '').split(/<\/?(?:p|div|h[1-6]|li|br)\b[^>]*>/);
    for (let i = blocks.length - 1; i >= 0; i--) {
      const letters = (blocks[i].replace(/<[^>]*>|&[^;]+;/g, '').match(/[\p{L}\p{N}]/gu) || []).length;
      if (letters > 0) return Math.max(0, book.characters - letters - 1);
    }
    return Math.max(0, book.characters - 1);
  }

  function setBookmark({ requestId, ttuId, characters, progress, modified }) {
    enqueue(async () => {
      try {
        await withDb(async (db) => {
          // A position that is not a number would make ttu open the book nowhere: keep the old one.
          if (!Number.isFinite(characters) || !db.objectStoreNames.contains('bookmark')) return;
          // Another reader or edition may count more characters than this book has: past its end ttu shows an
          // empty page that no page turn leaves. Read only near the end, as the record holds the whole book.
          if (progress > 0.9 && db.objectStoreNames.contains('data')) {
            const book = await done(db.transaction('data').objectStore('data').get(ttuId));
            if (book && book.characters > 0) characters = Math.min(characters, lastPlace(book));
          }
          const transaction = db.transaction('bookmark', 'readwrite');
          // Bridge writes come from sync pulls, jumps, or restores, not the reader turning a page.
          window.__honmaniIgnoreBookmarkSaves = (window.__honmaniIgnoreBookmarkSaves || 0) + 1;
          try {
            transaction.objectStore('bookmark').put({
              dataId: ttuId,
              exploredCharCount: Math.max(0, Math.floor(characters)),
              progress: Number.isFinite(progress) ? Math.min(1, Math.max(0, progress)) : 0,
              lastBookmarkModified: Number.isFinite(modified) && modified > 0 ? modified : Date.now(),
            });
          } finally {
            window.__honmaniIgnoreBookmarkSaves = Math.max(0, (window.__honmaniIgnoreBookmarkSaves || 1) - 1);
          }
          await committed(transaction);
        });
      } catch (error) {
        // No database: ttu opens the book at its start, as without sync.
      }
      post({ type: 'library.bookmarkSet', requestId });
    });
  }

  /** Lists (id, title) pairs from the data store's title index without reading book HTML or blobs. */
  function readKnownBooks(store) {
    return new Promise((resolve, reject) => {
      if (!store.indexNames.contains('title')) {
        resolve([]);
        return;
      }
      const list = [];
      const cursorRequest = store.index('title').openKeyCursor();
      cursorRequest.onsuccess = () => {
        const cursor = cursorRequest.result;
        if (!cursor) {
          resolve(list);
          return;
        }
        if (typeof cursor.primaryKey === 'number' && typeof cursor.key === 'string') {
          list.push({ id: cursor.primaryKey, title: cursor.key });
        }
        cursor.continue();
      };
      cursorRequest.onerror = () => reject(cursorRequest.error);
    });
  }

  function progress() {
    enqueue(async () => {
      if (window.__honmaniPendingBookmarkSave) {
        try {
          await window.__honmaniPendingBookmarkSave;
        } catch (error) {
          // Ignore flush errors; still read whatever bookmarks exist.
        }
      }
      if (typeof window.honmaniAwaitBookmarkWrites === 'function') {
        try {
          await window.honmaniAwaitBookmarkWrites();
        } catch (error) {
          // Ignore write-drain errors.
        }
      }
      let books = [];
      let known = [];
      try {
        const result = await withDb(async (db) => {
          const hasBookmark = db.objectStoreNames.contains('bookmark');
          const hasData = db.objectStoreNames.contains('data');
          if (!hasBookmark && !hasData) return { books: [], known: [] };
          const stores = [hasBookmark && 'bookmark', hasData && 'data'].filter(Boolean);
          const transaction = db.transaction(stores, 'readonly');
          const [bookmarks, knownBooks] = await Promise.all([
            hasBookmark ? done(transaction.objectStore('bookmark').getAll()) : Promise.resolve([]),
            hasData ? readKnownBooks(transaction.objectStore('data')) : Promise.resolve([]),
          ]);
          const parsed = bookmarks
            .map((bookmark) => ({
              id: bookmark.dataId,
              progress: toFraction(bookmark.progress),
              characters: Number.isFinite(bookmark.exploredCharCount) ? Math.max(0, bookmark.exploredCharCount) : null,
            }))
            .filter((book) => typeof book.id === 'number' && book.progress !== null);
          return { books: parsed, known: knownBooks };
        });
        books = result.books;
        known = result.known;
      } catch (error) {
        // No database yet: no progress.
      }
      post({ type: 'library.progress', books, known });
    });
  }

  function prewarm({ ttuId }) {
    const id = Number(ttuId);
    if (!Number.isFinite(id) || id <= 0) return;
    window.__honmaniPrewarmId = id;
    window.dispatchEvent(new CustomEvent('honmani-prewarm', { detail: { ttuId: id } }));
  }

  function open({ ttuId }) {
    navigate({ path: `/b?id=${Number(ttuId)}`, replace: location.pathname === '/b' });
  }

  function preopen({ ttuId }) {
    const id = Number(ttuId);
    if (!Number.isFinite(id) || id <= 0) return;
    window.__honmaniParked = true;
    window.__honmaniPreopenId = id;
    open({ ttuId: id });
  }

  function park({ parked, flush = false } = {}) {
    const isParked = Boolean(parked);
    if (isParked) {
      // Flush user-triggered end-of-book and pending bookmark saves before marking the page
      // parked so they count as part of the book just left (never as pre-open activity).
      if (flush) {
        window.__honmaniPendingBookmarkSave = null;
        window.__honmaniFlushingPark = (window.__honmaniFlushingPark || 0) + 1;
        let pendingSave = null;
        try {
          window.dispatchEvent(new CustomEvent('honmani:park-flush'));
          pendingSave = window.__honmaniPendingBookmarkSave;
        } finally {
          if (pendingSave && typeof pendingSave.finally === 'function') {
            pendingSave.finally(() => {
              window.__honmaniFlushingPark = Math.max(0, (window.__honmaniFlushingPark || 1) - 1);
            });
          } else {
            window.__honmaniFlushingPark = Math.max(0, (window.__honmaniFlushingPark || 1) - 1);
          }
        }
      }
      window.__honmaniParked = true;
      const selection = window.getSelection && window.getSelection();
      if (selection) selection.removeAllRanges();
      if (window.honmaniReadAloud && typeof window.honmaniReadAloud.stop === 'function') {
        window.honmaniReadAloud.stop();
      }
      if (window.honmaniAudiobook && typeof window.honmaniAudiobook.clear === 'function') {
        window.honmaniAudiobook.clear();
      }
      if (window.honmaniFollow && typeof window.honmaniFollow.clear === 'function') {
        window.honmaniFollow.clear();
      }
      window.dispatchEvent(new CustomEvent('honmani:park', { detail: { parked: true, flush: Boolean(flush) } }));
    } else {
      window.__honmaniParked = false;
      window.__honmaniPreopenId = null;
      window.dispatchEvent(new CustomEvent('honmani:park', { detail: { parked: false, flush: false } }));
    }
  }

  function navigate({ path, replace = false }) {
    // Only paths on the reader's own origin.
    if (typeof path !== 'string' || !path.startsWith('/') || path.startsWith('//')) return;
    // Browsers read a backslash as a slash, so "/\host" is protocol-relative: check what it resolves to.
    let resolved;
    try {
      resolved = new URL(path, location.href);
    } catch (error) {
      return;
    }
    if (resolved.origin !== location.origin) return;
    const target = resolved.pathname + resolved.search + resolved.hash;
    // ttu's router listens for link clicks on its root element, the first child of <body>.
    const root = document.body && document.body.firstElementChild;
    if (!root) {
      location.assign(target);
      return;
    }
    const link = document.createElement('a');
    link.href = target;
    if (replace) link.setAttribute('data-sveltekit-replacestate', '');
    link.hidden = true;
    root.appendChild(link);
    link.click();
    link.remove();
  }

  watchDataWrites();
  watchImportErrors();
  window.honmaniLibrary = Object.freeze({ ensure, remove, resetProgress, bookmark, setBookmark, progress, prewarm, preopen, park, open, navigate });
})();
