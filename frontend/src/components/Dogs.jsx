import { useEffect, useMemo, useRef, useState } from 'react';
import { LuDog, LuPencil, LuPlus, LuTrash2 } from 'react-icons/lu';
import { useLocation, useNavigate } from 'react-router-dom';
import { pageCount, pageOf } from '../lib/paging';
import DogService from '../services/DogService.js';
import { Badge, Button, ConfirmDialog, DataTable, EmptyState, IconButton, PageHeader, Pagination, Panel, SearchInput, StakeBadge, useToast } from './ui';

/** Dogs drawn at a time. The search looks through every dog, whatever page is open. */
const PAGE_SIZE = 100;
const PATH = '/dogs/all';

/** The page and search of the address, so editing a dog comes back to where the list was. */
function readView(search) {
  const params = new URLSearchParams(search);
  return { search: params.get('dog') || '', page: Math.max(1, Number.parseInt(params.get('page') || '1', 10) || 1) };
}

function writeView({ search, page }) {
  const params = new URLSearchParams();
  if (search.trim()) params.set('dog', search.trim());
  if (page > 1) params.set('page', String(page));
  const query = params.toString();
  return query ? `?${query}` : '';
}

function Dogs() {
  const navigate = useNavigate();
  const location = useLocation();
  const toast = useToast();
  const initial = useRef(readView(location.search)).current;
  const [dogs, setDogs] = useState([]);
  const [search, setSearch] = useState(initial.search);
  const [page, setPage] = useState(initial.page);
  const [loading, setLoading] = useState(true);
  const [pendingDelete, setPendingDelete] = useState(null);
  const [deleting, setDeleting] = useState(false);
  const listRef = useRef(null);
  const turned = useRef(false);

  // The list without the dogs' scores: name, owner and points are all this page shows.
  useEffect(() => {
    let cancelled = false;
    DogService.getDogList().then((data) => {
      if (cancelled) return;
      setDogs(Array.isArray(data) ? data : []);
      setLoading(false);
    });
    return () => {
      cancelled = true;
    };
  }, []);

  const visible = useMemo(() => (search.trim() ? dogs.filter((dog) => dog.number.toString().includes(search.trim())) : dogs), [dogs, search]);
  const shown = pageOf(visible, page, PAGE_SIZE);
  const currentPage = Math.min(page, pageCount(visible.length, PAGE_SIZE));
  const paged = visible.length > PAGE_SIZE;

  const query = writeView({ search, page: loading ? page : currentPage });
  useEffect(() => {
    if (query !== location.search) navigate({ pathname: PATH, search: query }, { replace: true });
  }, [query, location.search, navigate]);

  const turnTo = (next) => {
    turned.current = true;
    setPage(next);
  };
  useEffect(() => {
    if (!turned.current) return;
    turned.current = false;
    listRef.current?.scrollIntoView({ block: 'start' });
  }, [page]);

  const confirmDelete = async () => {
    setDeleting(true);
    const result = await DogService.deleteDog(pendingDelete.number);
    setDeleting(false);
    if (Array.isArray(result)) {
      setDogs((current) => current.filter((dog) => dog.number !== pendingDelete.number));
      toast.success(`Dog ${pendingDelete.number} removed.`);
      setPendingDelete(null);
    } else {
      toast.error(`Dog ${pendingDelete.number} could not be removed.`);
    }
  };

  // Not every hunt uses registration numbers: the column is there once one dog has one.
  const hasRegistrationNumbers = useMemo(() => dogs.some((dog) => dog.registrationNumber), [dogs]);

  const columns = [
    { key: 'number', header: 'Dog', numeric: true, width: '4.5rem', cellClassName: 'font-semibold' },
    {
      key: 'name',
      header: 'Name',
      render: (dog) => (
        <span className="inline-flex flex-wrap items-center gap-x-2 gap-y-1">
          <span className="font-medium">{dog.name}</span>
          {dog.oneDayOption && <Badge tone="brass">One Day Option</Badge>}
          {dog.scratched && <Badge tone="warning">Scratched</Badge>}
        </span>
      ),
    },
    ...(hasRegistrationNumbers ? [{ key: 'registrationNumber', header: 'Registration no.', cellClassName: 'tabular whitespace-nowrap', render: (dog) => dog.registrationNumber || '' }] : []),
    { key: 'stake', header: 'Stake', render: (dog) => <StakeBadge stake={dog.stake} /> },
    { key: 'owner', header: 'Owner', render: (dog) => [dog.owner, [dog.ownerTown, dog.ownerState].filter(Boolean).join(', ')].filter(Boolean).join(' · ') },
    { key: 'sire', header: 'Sire', cellClassName: 'text-ink-muted' },
    { key: 'dam', header: 'Dam', cellClassName: 'text-ink-muted' },
    {
      key: 'points',
      header: 'Points',
      numeric: true,
      width: '6rem',
      cellClassName: 'font-semibold',
      // A scratched dog is out of the final standings: it stands on 0, whatever it had earned.
      render: (dog) => (dog.scratched ? <span title={`Earned ${dog.points ?? 0} before the scratch`}>0</span> : (dog.points ?? 0)),
    },
    {
      key: 'actions',
      header: '',
      align: 'right',
      width: '5.5rem',
      render: (dog) => (
        <div className="flex justify-end gap-1">
          <IconButton icon={LuPencil} label={`Edit dog ${dog.number}`} onClick={() => navigate('/dogs/edit', { state: { dog, from: `${PATH}${query}` } })} />
          <IconButton icon={LuTrash2} label={`Remove dog ${dog.number}`} tone="danger" onClick={() => setPendingDelete(dog)} />
        </div>
      ),
    },
  ];

  const pager = paged ? <Pagination page={currentPage} pageSize={PAGE_SIZE} total={visible.length} onChange={turnTo} noun="dogs" /> : null;

  return (
    <>
      <PageHeader
        title="Dogs"
        description={loading ? 'Loading' : `${dogs.length} registered${search.trim() ? `, ${visible.length} with a number containing "${search.trim()}"` : ''}`}
        actions={
          <>
            <SearchInput
              value={search}
              onChange={(value) => {
                setSearch(value);
                setPage(1);
              }}
              placeholder="Find by dog number"
              className="w-56"
            />
            <Button variant="primary" icon={LuPlus} onClick={() => navigate('/dogs/add')}>
              Add dogs
            </Button>
          </>
        }
      />

      <Panel ref={listRef} className="scroll-mt-4">
        {pager && <div className="border-b border-line px-4 py-2.5">{pager}</div>}
        <DataTable
          columns={columns}
          rows={shown}
          rowKey={(dog) => dog.number}
          stickyHeader
          empty={
            loading ? (
              <p className="text-center text-small text-ink-muted">Loading dogs</p>
            ) : search.trim() ? (
              <EmptyState compact title={`No dog number contains "${search.trim()}"`} description="Check the number or clear the search." />
            ) : (
              <EmptyState
                icon={LuDog}
                title="No dogs registered"
                description="Register the dogs entered in this hunt. Owners, sires and dams are printed on the reports."
                action={
                  <Button variant="primary" icon={LuPlus} onClick={() => navigate('/dogs/add')}>
                    Add dogs
                  </Button>
                }
              />
            )
          }
        />
        {pager && <div className="border-t border-line px-4 py-2.5">{pager}</div>}
      </Panel>

      <ConfirmDialog
        open={Boolean(pendingDelete)}
        onClose={() => setPendingDelete(null)}
        onConfirm={confirmDelete}
        busy={deleting}
        danger
        title={pendingDelete ? `Remove dog ${pendingDelete.number}?` : ''}
        description={pendingDelete ? `${pendingDelete.name || `Dog ${pendingDelete.number}`} and every score recorded for this dog are removed from the hunt.` : ''}
        confirmLabel="Remove dog"
      />
    </>
  );
}

export default Dogs;
