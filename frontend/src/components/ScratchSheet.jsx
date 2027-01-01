import { useEffect, useMemo, useState } from 'react';
import { LuFlag } from 'react-icons/lu';
import { useHunt } from '../hooks/useHunt';
import { huntDays, OTHER_SCRATCH_REASON, SCRATCH_FAULTS, scratchFaultLabel } from '../lib/hunt';
import { TIME_HELP, formatTime, parseTime } from '../lib/time';
import DogService from '../services/DogService';
import { Alert, Button, DataTable, EmptyState, Field, Input, PageHeader, Panel, PanelBody, PanelFooter, PanelHeader, SearchInput, Select, TimeInput, useToast } from './ui';

// No fault is chosen to begin with: one that stood there already would be recorded against a dog
// by anybody who forgot the list.
const emptyScratch = { dogNumber: '', day: 1, time: '', judgeNumber: '', reason: '', otherReason: '' };

function ScratchSheet() {
  const toast = useToast();
  const { hunt } = useHunt();
  const [search, setSearch] = useState('');
  const [scratches, setScratches] = useState([]);
  const [loading, setLoading] = useState(true);
  const [values, setValues] = useState(emptyScratch);
  const [errors, setErrors] = useState({});
  const [saving, setSaving] = useState(false);

  const load = async () => {
    const data = await DogService.getScratches();
    setScratches(Array.isArray(data) ? data : []);
    setLoading(false);
  };

  useEffect(() => {
    load();
  }, []);

  const visible = useMemo(
    () => (search ? scratches.filter((scratch) => scratch.dogNumber.toString().includes(search.trim())) : scratches),
    [scratches, search],
  );

  const set = (field) => (event) => {
    setValues((current) => ({ ...current, [field]: event.target.value }));
    setErrors((current) => {
      const next = { ...current };
      delete next[field];
      return next;
    });
  };

  const handleSubmit = async (event) => {
    event.preventDefault();
    // The fault is kept in words, as the sheets print it; "Other" keeps what was typed.
    const other = values.reason === OTHER_SCRATCH_REASON;
    const reason = other ? values.otherReason.trim() : values.reason;
    if (!reason) {
      setErrors({ reason: other ? 'Say why the dog was scratched.' : 'Choose why the dog was scratched.' });
      return;
    }
    // The time may be typed without the colon; it is sent as HH:MM.
    const time = parseTime(values.time);
    if (values.time.trim() && !time) {
      setErrors({ time: TIME_HELP });
      return;
    }
    setSaving(true);
    const response = await DogService.postScratch({
      dogNumber: values.dogNumber.trim(),
      day: Number(values.day),
      time: time || '',
      judgeNumber: Number(values.judgeNumber),
      reason,
    });
    setSaving(false);
    if (response && response.fields) {
      setErrors(response.fields);
      return;
    }
    if (response && response.message) {
      setErrors({ general: response.message });
      return;
    }
    toast.success(`Dog ${values.dogNumber} scratched.`);
    setValues(emptyScratch);
    setErrors({});
    load();
  };

  const columns = [
    { key: 'day', header: 'Day', numeric: true, width: '4rem', render: (scratch) => scratch.day ?? 1 },
    { key: 'dogNumber', header: 'Dog', numeric: true, width: '5rem', cellClassName: 'font-semibold' },
    // A dog may have been entered without a name: then there is nothing to show. "unknown" is for a scratch that never got one.
    { key: 'dogName', header: 'Name', render: (scratch) => (scratch.dogName == null ? <span className="text-ink-faint">unknown</span> : scratch.dogName) },
    { key: 'time', header: 'Time', width: '6rem', cellClassName: 'tabular', render: (scratch) => formatTime(scratch.time) },
    { key: 'judgeNumber', header: 'Judge', numeric: true, width: '5rem' },
    { key: 'reason', header: 'Reason' },
  ];

  return (
    <>
      <PageHeader
        title="Scratch sheet"
        description="Dogs taken out of the hunt, with the judge who recorded it and the fault or reason."
        actions={<SearchInput value={search} onChange={setSearch} placeholder="Find by dog number" className="w-56" />}
      />

      <div className="grid gap-6 lg:grid-cols-[minmax(0,1fr)_320px]">
        <Panel className="self-start">
          <DataTable
            columns={columns}
            rows={visible}
            rowKey={(scratch) => scratch.id}
            empty={
              loading ? (
                <p className="text-center text-small text-ink-muted">Loading scratches</p>
              ) : search ? (
                <EmptyState compact title={`No scratch for a dog number containing "${search}"`} />
              ) : (
                <EmptyState icon={LuFlag} title="No scratches" description="Record a scratch with the form when a dog is taken out of the hunt." />
              )
            }
          />
        </Panel>

        <form onSubmit={handleSubmit} noValidate>
          <Panel>
            <PanelHeader title="Record a scratch" />
            <PanelBody className="flex flex-col gap-4">
              {errors.general && <Alert tone="danger">{errors.general}</Alert>}
              <Field label="Dog number" required error={errors.dogNumber}>
                {({ id, invalid }) => <Input id={id} type="text" inputMode="numeric" invalid={invalid} value={values.dogNumber} onChange={set("dogNumber")} className="tabular" />}
              </Field>
              <div className="grid grid-cols-2 gap-3">
                <Field label="Day" required error={errors.day}>
                  {({ id, invalid }) => (
                    <Select id={id} invalid={invalid} value={values.day} onChange={set('day')}>
                      {huntDays(hunt).map((day) => (
                        <option key={day} value={day}>
                          Day {day}
                        </option>
                      ))}
                    </Select>
                  )}
                </Field>
                <Field label="Time" required error={errors.time} hint={errors.time ? undefined : '0600 or 06:00'}>
                  {({ id, invalid }) => <TimeInput id={id} invalid={invalid} value={values.time} onChange={(value) => set('time')({ target: { value } })} />}
                </Field>
              </div>
              <Field label="Judge number" required error={errors.judgeNumber}>
                {({ id, invalid }) => <Input id={id} type="number" numeric min={1} invalid={invalid} value={values.judgeNumber} onChange={set('judgeNumber')} />}
              </Field>
              <Field label="Reason" required error={values.reason === OTHER_SCRATCH_REASON ? undefined : errors.reason}>
                {({ id, invalid }) => (
                  <Select id={id} invalid={invalid} value={values.reason} onChange={set('reason')}>
                    <option value="">Choose the fault</option>
                    {SCRATCH_FAULTS.map((fault) => (
                      <option key={fault.code} value={fault.name}>
                        {scratchFaultLabel(fault)}
                      </option>
                    ))}
                    <option value={OTHER_SCRATCH_REASON}>{OTHER_SCRATCH_REASON}</option>
                  </Select>
                )}
              </Field>
              {values.reason === OTHER_SCRATCH_REASON && (
                <Field label="What happened" required error={errors.reason}>
                  {({ id, invalid }) => <Input id={id} invalid={invalid} value={values.otherReason} onChange={set('otherReason')} autoFocus />}
                </Field>
              )}
            </PanelBody>
            <PanelFooter>
              <Button variant="primary" type="submit" loading={saving}>
                Scratch dog
              </Button>
            </PanelFooter>
          </Panel>
        </form>
      </div>
    </>
  );
}

export default ScratchSheet;
