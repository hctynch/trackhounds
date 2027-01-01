import { useEffect, useState } from 'react';
import { useLocation, useNavigate } from 'react-router-dom';
import DogService from '../services/DogService';
import { Button, Field, Input, PageHeader, Panel, PanelBody, PanelFooter, PanelHeader, STAKE_LABELS, SegmentedControl, useToast } from './ui';

const STAKES = ['ALL_AGE', 'DERBY'].map((value) => ({ value, label: STAKE_LABELS[value] }));

function EditDog() {
  const location = useLocation();
  const navigate = useNavigate();
  const toast = useToast();
  const { dog } = location.state || {};
  // The dog list says where it was (page and search), so it is found again as it was left.
  const backTo = location.state?.from || '/dogs/all';
  const [values, setValues] = useState({
    number: dog?.number || '',
    name: dog?.name || '',
    registrationNumber: dog?.registrationNumber || '',
    oneDayOption: Boolean(dog?.oneDayOption),
    stake: dog?.stake || 'ALL_AGE',
    owner: dog?.owner || '',
    ownerTown: dog?.ownerTown || '',
    ownerState: dog?.ownerState || '',
    sire: dog?.sire || '',
    dam: dog?.dam || '',
  });
  const [errors, setErrors] = useState({});
  const [saving, setSaving] = useState(false);

  useEffect(() => {
    if (!dog) navigate(backTo);
  }, [dog, navigate, backTo]);

  if (!dog) return null;

  const set = (field) => (event) => setValues((current) => ({ ...current, [field]: event.target.value }));

  const handleSubmit = async (event) => {
    event.preventDefault();
    const found = {};
    const number = values.number.trim();
    // The number is all a dog needs: a dog entered without a name or an owner can be saved as it is.
    if (!/^[0-9]{1,6}$/.test(number)) found.number = 'Dog numbers are digits only, for example 12 or 007.';
    setErrors(found);
    if (Object.keys(found).length > 0) return;

    setSaving(true);
    if (number !== dog.number) {
      // The number is the dog's identity: scores and scratches move with it on the server.
      const moved = await DogService.renumberDog(dog.number, number);
      if (!moved || moved.fields || moved instanceof Error) {
        setSaving(false);
        setErrors(moved?.fields || { number: 'The number could not be changed.' });
        return;
      }
    }
    const data = await DogService.editDog({
      ...values,
      number,
      name: values.name.trim(),
      owner: values.owner.trim(),
      registrationNumber: values.registrationNumber.trim(),
      ownerTown: values.ownerTown.trim(),
      ownerState: values.ownerState.trim(),
      points: dog.points,
    });
    setSaving(false);
    if (data instanceof Error) {
      setErrors(data.response?.data?.fields || { name: 'The changes could not be saved.' });
      return;
    }
    if (data && data.fields) {
      setErrors(data.fields);
      return;
    }
    toast.success(number !== dog.number ? `Dog ${dog.number} is now dog ${number}.` : `Dog ${number} updated.`);
    navigate(backTo);
  };

  return (
    <>
      <PageHeader
        backTo={backTo}
        backLabel="All dogs"
        title={`Dog ${dog.number}`}
        description="Changing the number moves the dog's scores and scratches with it. Points come from the scores. Only the number is needed: anything else may be left empty."
      />
      <form onSubmit={handleSubmit} noValidate className="max-w-2xl">
        <Panel>
          <PanelHeader title="Details" />
          <PanelBody className="grid gap-4 sm:grid-cols-2">
            <Field label="Number" required error={errors.number} hint="Digits only; leading zeros count.">
              {({ id, invalid }) => <Input id={id} invalid={invalid} type="text" inputMode="numeric" className="tabular" value={values.number} onChange={set('number')} />}
            </Field>
            <Field label="Points" hint={dog.scratched ? 'Earned before the scratch. A scratched dog stands on 0.' : undefined}>
              {({ id }) => <Input id={id} value={dog.points ?? 0} disabled numeric />}
            </Field>
            <Field label="Name" error={errors.name} className="sm:col-span-2">
              {({ id, invalid }) => <Input id={id} invalid={invalid} value={values.name} onChange={set('name')} autoFocus />}
            </Field>
            <Field
              label="Registration number"
              error={errors.registrationNumber}
              hint="Optional. The dog's number with another organization, as it is written there. Printed on the Grand total points sheet when it is filled in."
              className="sm:col-span-2"
            >
              {({ id, invalid }) => <Input id={id} invalid={invalid} value={values.registrationNumber} onChange={set('registrationNumber')} maxLength={40} autoComplete="off" />}
            </Field>
            <Field label="Stake" className="sm:col-span-2">
              <SegmentedControl
                label="Stake"
                options={STAKES}
                value={values.stake}
                onChange={(stake) => setValues((current) => ({ ...current, stake }))}
                className="self-start"
              />
            </Field>
            <div className="flex flex-col gap-1.5 sm:col-span-2">
              <label className="flex items-center gap-2 text-body font-medium text-ink">
                <input
                  type="checkbox"
                  checked={values.oneDayOption}
                  onChange={(event) => setValues((current) => ({ ...current, oneDayOption: event.target.checked }))}
                  className="size-4 cursor-pointer accent-pine-700"
                />
                One Day Option
              </label>
              <p className="text-small text-ink-muted">Printed beside the dog on every sheet it is on. The scores are not changed by it.</p>
            </div>
            <Field label="Owner" error={errors.owner} className="sm:col-span-2">
              {({ id, invalid }) => <Input id={id} invalid={invalid} value={values.owner} onChange={set('owner')} />}
            </Field>
            <Field label="Owner's town" hint="Printed with the state on the Grand total points sheet.">
              {({ id }) => <Input id={id} value={values.ownerTown} onChange={set('ownerTown')} />}
            </Field>
            <Field label="Owner's state">{({ id }) => <Input id={id} value={values.ownerState} onChange={set('ownerState')} placeholder="SC" />}</Field>
            <Field label="Sire">{({ id }) => <Input id={id} value={values.sire} onChange={set('sire')} />}</Field>
            <Field label="Dam">{({ id }) => <Input id={id} value={values.dam} onChange={set('dam')} />}</Field>
          </PanelBody>
          <PanelFooter>
            <Button variant="secondary" onClick={() => navigate(backTo)} disabled={saving}>
              Cancel
            </Button>
            <Button variant="primary" type="submit" loading={saving}>
              Save changes
            </Button>
          </PanelFooter>
        </Panel>
      </form>
    </>
  );
}

export default EditDog;
