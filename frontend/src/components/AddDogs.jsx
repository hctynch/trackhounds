import { useEffect, useRef, useState } from 'react';
import { LuFileDown, LuFileUp, LuPlus } from 'react-icons/lu';
import { downloadFile } from '../lib/download';
import { useNavigate } from 'react-router-dom';
import { useHunt } from '../hooks/useHunt';
import { dogsFromCsv } from '../lib/csv';
import { stakeForNumber } from '../lib/hunt';
import DogService from '../services/DogService';
import { Alert, Button, CellInput, Field, Input, PageHeader, Panel, PanelBody, PanelFooter, PanelHeader, STAKE_LABELS, useToast } from './ui';

// The registration number and the One Day Option box come last: a hunt that does not use them
// tabs through the row as before.
const FIELDS = ['number', 'name', 'stake', 'sire', 'dam', 'owner', 'ownerTown', 'ownerState', 'registrationNumber', 'oneDayOption'];
const emptyRow = () => ({ number: '', name: '', stake: 'ALL_AGE', sire: '', dam: '', owner: '', ownerTown: '', ownerState: '', registrationNumber: '', oneDayOption: false });
const isBlank = (dog) => !dog.number && !dog.name && !dog.sire && !dog.dam && !dog.owner && !dog.ownerTown && !dog.ownerState && !dog.registrationNumber && !dog.oneDayOption;
/** A row is a dog as soon as it has a number: nothing else is needed to enter one. */
const hasNumber = (dog) => String(dog.number ?? '').trim() !== '';
const trimmed = (value) => String(value ?? '').trim();
/** The same limit the server keeps (DogEntity.REGISTRATION_NUMBER_LENGTH). */
const REGISTRATION_NUMBER_LENGTH = 40;
const CSV_COLUMNS = 'number, name, stake, sire, dam, owner, owner town, owner state, registration number and one day option';

/**
 * Register several dogs at once. A dog needs its number and nothing else: the name, the sire, the
 * dam and the owner can be typed now, or later on the dog's own page, or never. Arrow keys move
 * between cells; sire and dam offer the names already typed in other rows so litters can be entered
 * quickly. A CSV file (number, name, stake, sire, dam, owner, owner town, owner state, registration
 * number, one day option) fills the rows in one go. The registration number is the one another
 * organization knows the dog by. The last box of a row marks the dog as a One Day Option, which the
 * sheets print beside it.
 */
function AddDogs() {
  const navigate = useNavigate();
  const toast = useToast();
  const { hunt } = useHunt();
  const [dogs, setDogs] = useState(Array.from({ length: 7 }, emptyRow));
  const [owner, setOwner] = useState('');
  const [ownerTown, setOwnerTown] = useState('');
  const [ownerState, setOwnerState] = useState('');
  const [errors, setErrors] = useState({});
  const [submitted, setSubmitted] = useState(false);
  const [saving, setSaving] = useState(false);
  const [suggestions, setSuggestions] = useState([]);
  const [activeField, setActiveField] = useState({ index: -1, field: '' });
  const [highlighted, setHighlighted] = useState(-1);
  const inputRefs = useRef({});
  const suggestionRefs = useRef({});
  const fileRef = useRef(null);
  const [importNotes, setImportNotes] = useState([]);

  const importCsv = async (event) => {
    const file = event.target.files?.[0];
    event.target.value = '';
    if (!file) return;
    const text = await file.text();
    const { dogs: imported, skipped } = dogsFromCsv(text, hunt);
    setImportNotes(skipped.map((entry) => entry.reason));
    if (imported.length === 0) {
      toast.error(skipped.length > 0 ? 'No dogs could be read from that file.' : 'That file has no dog rows.');
      return;
    }
    setSubmitted(false);
    setErrors({});
    setDogs((current) => [...current.filter((dog) => !isBlank(dog)), ...imported.map((dog) => ({ ...emptyRow(), ...dog }))]);
    const skippedNote = skipped.length > 0 ? ` ${skipped.length} ${skipped.length === 1 ? 'row was' : 'rows were'} skipped.` : '';
    toast.success(`${imported.length} ${imported.length === 1 ? 'dog' : 'dogs'} read from ${file.name}.${skippedNote}`);
  };

  const closeSuggestions = () => {
    setSuggestions([]);
    setActiveField({ index: -1, field: '' });
    setHighlighted(-1);
  };

  const generateSuggestions = (field, value) => {
    if (!value) {
      setSuggestions([]);
      return;
    }
    const unique = Array.from(new Set(dogs.map((dog) => dog[field]).filter((entry) => entry && entry.trim() !== '')));
    setSuggestions(unique.filter((entry) => entry.toLowerCase().includes(value.toLowerCase()) && entry.toLowerCase() !== value.toLowerCase()));
    setHighlighted(-1);
  };

  const handleChange = (index, field, value) => {
    setSubmitted(false);
    setDogs((current) => {
      const next = current.map((dog, i) => (i === index ? { ...dog, [field]: value } : dog));
      if (field === 'number') {
        const stake = stakeForNumber(hunt, parseInt(value, 10));
        if (stake) next[index].stake = stake;
      }
      return next;
    });
    if (field === 'sire' || field === 'dam') {
      setActiveField({ index, field });
      generateSuggestions(field, value);
    } else {
      closeSuggestions();
    }
  };

  const selectSuggestion = (suggestion) => {
    const { index, field } = activeField;
    if (index < 0 || !field) return;
    setDogs((current) => current.map((dog, i) => (i === index ? { ...dog, [field]: suggestion } : dog)));
    closeSuggestions();
    const nextKey = field === 'sire' ? `dam-${index}` : `number-${index + 1}`;
    inputRefs.current[nextKey]?.focus();
  };

  const moveFocus = (event, index, field) => {
    const column = FIELDS.indexOf(field);
    let target = null;
    if (event.key === 'ArrowRight' && column < FIELDS.length - 1) target = `${FIELDS[column + 1]}-${index}`;
    if (event.key === 'ArrowLeft' && column > 0) target = `${FIELDS[column - 1]}-${index}`;
    if (event.key === 'ArrowUp' && index > 0) target = `${field}-${index - 1}`;
    if (event.key === 'ArrowDown' && index < dogs.length - 1) target = `${field}-${index + 1}`;
    if (target) {
      event.preventDefault();
      inputRefs.current[target]?.focus();
      closeSuggestions();
    }
  };

  const handleKeyDown = (event, index, field) => {
    const showing = suggestions.length > 0 && activeField.index === index && activeField.field === field;
    if (!showing) {
      moveFocus(event, index, field);
      return;
    }
    switch (event.key) {
      case 'ArrowDown':
        event.preventDefault();
        setHighlighted((current) => (current < suggestions.length - 1 ? current + 1 : 0));
        break;
      case 'ArrowUp':
        if (highlighted === -1) {
          moveFocus(event, index, field);
        } else {
          event.preventDefault();
          setHighlighted((current) => (current > 0 ? current - 1 : suggestions.length - 1));
        }
        break;
      case 'Tab':
      case 'Enter':
        if (highlighted >= 0) {
          event.preventDefault();
          selectSuggestion(suggestions[highlighted]);
        } else if (event.key === 'Tab') {
          closeSuggestions();
        }
        break;
      case 'Escape':
        event.preventDefault();
        closeSuggestions();
        break;
      default:
        moveFocus(event, index, field);
    }
  };

  useEffect(() => {
    const handleClickOutside = (event) => {
      const inside = Object.values(suggestionRefs.current).some((ref) => ref && ref.contains(event.target));
      if (!inside && suggestions.length > 0) closeSuggestions();
    };
    document.addEventListener('mousedown', handleClickOutside);
    return () => document.removeEventListener('mousedown', handleClickOutside);
  }, [suggestions]);

  // A row with something in it and no number cannot be a dog; say so as soon as it appears.
  const rowErrors = {};
  dogs.forEach((dog, index) => {
    if (!isBlank(dog) && !hasNumber(dog)) rowErrors[`row${index}`] = `Row ${index + 1}: enter the dog's number, or clear the row.`;
  });
  const allErrors = { ...rowErrors, ...(submitted ? errors : {}) };
  const errorList = Object.values(allErrors);

  const handleSubmit = async () => {
    // The rows that are dogs, each with its place in the table: the server answers by the place in
    // the list it was sent, which is another number once a row above was left empty.
    const entered = dogs.map((dog, index) => ({ dog, index })).filter(({ dog }) => hasNumber(dog));
    const toSave = entered.map(({ dog }) => {
      const usesTopOwner = !trimmed(dog.owner);
      return {
        ...dog,
        number: trimmed(dog.number),
        name: trimmed(dog.name),
        sire: trimmed(dog.sire),
        dam: trimmed(dog.dam),
        owner: trimmed(dog.owner) || trimmed(owner),
        ownerTown: trimmed(dog.ownerTown || (usesTopOwner ? ownerTown : '')),
        ownerState: trimmed(dog.ownerState || (usesTopOwner ? ownerState : '')),
        registrationNumber: trimmed(dog.registrationNumber),
        oneDayOption: Boolean(dog.oneDayOption),
      };
    });
    setSubmitted(true);
    if (Object.keys(rowErrors).length > 0) return;
    if (toSave.length === 0) {
      setErrors({ general: 'Enter at least one dog. Its number is all a dog needs.' });
      return;
    }
    setSaving(true);
    const result = await DogService.createDogs(toSave);
    setSaving(false);
    if (result && result.fields) {
      const found = {};
      Object.entries(result.fields).forEach(([key, message]) => {
        const place = /^([A-Za-z]+)(\d+)$/.exec(key);
        const row = place ? entered[Number(place[2]) - 1]?.index : undefined;
        if (row === undefined) found[key] = message;
        else found[`${place[1]}${row + 1}`] = `Row ${row + 1}: ${message}`;
      });
      setErrors(found);
      return;
    }
    if (result && result.message) {
      setErrors({ general: result.message });
      return;
    }
    toast.success(`${toSave.length} ${toSave.length === 1 ? 'dog' : 'dogs'} registered.`);
    navigate('/dogs/all');
  };

  /** A cell is marked when the server refused it; the number also when the row has none. */
  const cellInvalid = (index, field) => Boolean(allErrors[`${field}${index + 1}`] || (field === 'number' && allErrors[`row${index}`]));

  const renderSuggestions = (index, field) =>
    suggestions.length > 0 &&
    activeField.index === index &&
    activeField.field === field && (
      <ul
        ref={(el) => {
          suggestionRefs.current[`${field}-${index}`] = el;
        }}
        role="listbox"
        className="absolute left-0 top-full z-10 mt-1 max-h-48 w-full min-w-40 overflow-y-auto rounded-md border border-line bg-surface py-1 shadow-pop"
      >
        {suggestions.map((suggestion, i) => (
          <li
            key={suggestion}
            role="option"
            aria-selected={highlighted === i}
            onMouseDown={() => selectSuggestion(suggestion)}
            className={`cursor-pointer px-3 py-1.5 text-small ${highlighted === i ? 'bg-pine-100 text-pine-800' : 'hover:bg-pine-50'}`}
          >
            {suggestion}
          </li>
        ))}
      </ul>
    );

  return (
    <>
      <PageHeader
        backTo="/dogs/all"
        backLabel="All dogs"
        title="Add dogs"
        description={hunt ? `Registering for ${hunt.title}. Arrow keys move between cells.` : 'Create a hunt before registering dogs.'}
      />

      <div className="flex flex-col gap-6">
        <Panel>
          <PanelBody className="grid max-w-3xl gap-4 sm:grid-cols-[minmax(0,2fr)_minmax(0,1.4fr)_7rem]">
            <Field label="Owner" hint="Used, with the town and state, for every row that has no owner of its own.">
              {({ id }) => <Input id={id} value={owner} onChange={(event) => setOwner(event.target.value)} placeholder="Owner or kennel" autoFocus />}
            </Field>
            <Field label="Owner's town">{({ id }) => <Input id={id} value={ownerTown} onChange={(event) => setOwnerTown(event.target.value)} placeholder="Town" />}</Field>
            <Field label="State">{({ id }) => <Input id={id} value={ownerState} onChange={(event) => setOwnerState(event.target.value)} placeholder="SC" />}</Field>
          </PanelBody>
        </Panel>

        {importNotes.length > 0 && <Alert tone="warning" title="Rows skipped from the file" items={importNotes} />}
        {errorList.length > 0 && <Alert tone="danger" title="Fix these before saving" items={errorList} />}

        <Panel>
          <PanelHeader
            title="Dogs"
            description="A dog needs only its number: the name, sire, dam and owner can be left empty and added later from All dogs. Numbers are digits and leading zeros count: 0 and 00 are different dogs. Numbers outside the hunt's ranges keep the stake you choose. The registration number is the dog's number with another organization: leave it empty when the hunt does not use them. Tick One Day Option for a dog entered that way: the sheets say so beside the dog."
            actions={
              <>
                <input ref={fileRef} type="file" accept=".csv,text/csv,text/plain" className="sr-only" tabIndex={-1} aria-hidden onChange={importCsv} />
                {/* The template ships with the app (frontend/public), so it downloads without an internet connection. */}
                <Button size="sm" icon={LuFileDown} onClick={() => downloadFile('dogs-template.csv', 'dogs-template.csv')} title={`Download an example CSV with the columns ${CSV_COLUMNS}`}>
                  Download template
                </Button>
                <Button size="sm" icon={LuFileUp} onClick={() => fileRef.current?.click()} title={`Read dogs from a CSV file with the columns ${CSV_COLUMNS}`}>
                  Import CSV
                </Button>
                <Button size="sm" icon={LuPlus} onClick={() => setDogs((current) => [...current, emptyRow()])}>
                  Add row
                </Button>
              </>
            }
          />
          <div className="overflow-x-auto">
            <table className="w-full border-collapse text-body">
              <thead>
                <tr className="border-b border-line-strong text-small font-medium text-ink-muted">
                  <th className="w-10 px-3 py-2 text-right font-medium"></th>
                  <th className="w-20 px-2 py-2 text-left font-medium">
                    Number
                    {/* The one cell a row needs, marked as the forms mark a field that must be filled in. */}
                    <span className="ml-0.5 text-brass-500" aria-hidden>
                      *
                    </span>
                  </th>
                  <th className="px-2 py-2 text-left font-medium">Name</th>
                  <th className="w-28 px-2 py-2 text-left font-medium">Stake</th>
                  <th className="px-2 py-2 text-left font-medium">Sire</th>
                  <th className="px-2 py-2 text-left font-medium">Dam</th>
                  <th className="px-2 py-2 text-left font-medium">Owner</th>
                  <th className="w-28 px-2 py-2 text-left font-medium">Town</th>
                  <th className="w-16 px-2 py-2 text-left font-medium">State</th>
                  <th className="w-36 px-2 py-2 text-left font-medium">Registration no.</th>
                  <th className="w-[4.5rem] px-2 py-2 text-center font-medium leading-tight">One Day Option</th>
                </tr>
              </thead>
              <tbody>
                {dogs.map((dog, index) => (
                  <tr key={index} className={`border-b border-line last:border-b-0 ${allErrors[`row${index}`] ? 'bg-danger-100/40' : ''}`}>
                    <td className="px-3 py-1.5 text-right text-small text-ink-faint tabular">{index + 1}</td>
                    <td className="px-2 py-1.5">
                      <CellInput
                        type="text"
                        inputMode="numeric"
                        pattern="[0-9]*"
                        name="number"
                        aria-label={`Row ${index + 1} number`}
                        ref={(el) => {
                          inputRefs.current[`number-${index}`] = el;
                        }}
                        invalid={cellInvalid(index,'number')}
                        value={dog.number}
                        onChange={(event) => handleChange(index, 'number', event.target.value)}
                        onKeyDown={(event) => handleKeyDown(event, index, 'number')}
                      />
                    </td>
                    <td className="px-2 py-1.5">
                      <CellInput
                        name="name"
                        aria-label={`Row ${index + 1} name`}
                        ref={(el) => {
                          inputRefs.current[`name-${index}`] = el;
                        }}
                        invalid={cellInvalid(index,'name')}
                        value={dog.name}
                        onChange={(event) => handleChange(index, 'name', event.target.value)}
                        onKeyDown={(event) => handleKeyDown(event, index, 'name')}
                      />
                    </td>
                    <td className="px-2 py-1.5">
                      <select
                        name="stake"
                        aria-label={`Row ${index + 1} stake`}
                        ref={(el) => {
                          inputRefs.current[`stake-${index}`] = el;
                        }}
                        value={dog.stake}
                        onChange={(event) => handleChange(index, 'stake', event.target.value)}
                        onKeyDown={(event) => handleKeyDown(event, index, 'stake')}
                        className={`h-8 w-full rounded-sm border bg-surface px-2 text-body ${cellInvalid(index,'stake') ? 'border-danger-600' : 'border-line hover:border-pine-300 focus-visible:border-pine-500'}`}
                      >
                        <option value="ALL_AGE">{STAKE_LABELS.ALL_AGE}</option>
                        <option value="DERBY">{STAKE_LABELS.DERBY}</option>
                      </select>
                    </td>
                    <td className="relative px-2 py-1.5">
                      <CellInput
                        name="sire"
                        aria-label={`Row ${index + 1} sire`}
                        autoComplete="off"
                        ref={(el) => {
                          inputRefs.current[`sire-${index}`] = el;
                        }}
                        invalid={cellInvalid(index,'sire')}
                        value={dog.sire}
                        onFocus={() => setActiveField({ index, field: 'sire' })}
                        onChange={(event) => handleChange(index, 'sire', event.target.value)}
                        onKeyDown={(event) => handleKeyDown(event, index, 'sire')}
                      />
                      {renderSuggestions(index, 'sire')}
                    </td>
                    <td className="relative px-2 py-1.5">
                      <CellInput
                        name="dam"
                        aria-label={`Row ${index + 1} dam`}
                        autoComplete="off"
                        ref={(el) => {
                          inputRefs.current[`dam-${index}`] = el;
                        }}
                        invalid={cellInvalid(index,'dam')}
                        value={dog.dam}
                        onFocus={() => setActiveField({ index, field: 'dam' })}
                        onChange={(event) => handleChange(index, 'dam', event.target.value)}
                        onKeyDown={(event) => handleKeyDown(event, index, 'dam')}
                      />
                      {renderSuggestions(index, 'dam')}
                    </td>
                    <td className="px-2 py-1.5">
                      <CellInput
                        name="owner"
                        aria-label={`Row ${index + 1} owner`}
                        placeholder={owner || ''}
                        ref={(el) => {
                          inputRefs.current[`owner-${index}`] = el;
                        }}
                        value={dog.owner}
                        onChange={(event) => handleChange(index, 'owner', event.target.value)}
                        onKeyDown={(event) => handleKeyDown(event, index, 'owner')}
                      />
                    </td>
                    <td className="px-2 py-1.5">
                      <CellInput
                        name="ownerTown"
                        aria-label={`Row ${index + 1} owner's town`}
                        placeholder={dog.owner ? '' : ownerTown}
                        ref={(el) => {
                          inputRefs.current[`ownerTown-${index}`] = el;
                        }}
                        value={dog.ownerTown}
                        onChange={(event) => handleChange(index, 'ownerTown', event.target.value)}
                        onKeyDown={(event) => handleKeyDown(event, index, 'ownerTown')}
                      />
                    </td>
                    <td className="px-2 py-1.5">
                      <CellInput
                        name="ownerState"
                        aria-label={`Row ${index + 1} owner's state`}
                        placeholder={dog.owner ? '' : ownerState}
                        ref={(el) => {
                          inputRefs.current[`ownerState-${index}`] = el;
                        }}
                        value={dog.ownerState}
                        onChange={(event) => handleChange(index, 'ownerState', event.target.value)}
                        onKeyDown={(event) => handleKeyDown(event, index, 'ownerState')}
                      />
                    </td>
                    <td className="px-2 py-1.5">
                      <CellInput
                        name="registrationNumber"
                        aria-label={`Row ${index + 1} registration number`}
                        autoComplete="off"
                        maxLength={REGISTRATION_NUMBER_LENGTH}
                        ref={(el) => {
                          inputRefs.current[`registrationNumber-${index}`] = el;
                        }}
                        invalid={Boolean(allErrors[`registrationNumber${index + 1}`])}
                        value={dog.registrationNumber}
                        onChange={(event) => handleChange(index, 'registrationNumber', event.target.value)}
                        onKeyDown={(event) => handleKeyDown(event, index, 'registrationNumber')}
                      />
                    </td>
                    <td className="px-2 py-1.5 text-center">
                      {/* A box to tick, reached with the arrow keys like the cells; the space bar ticks it. */}
                      <input
                        type="checkbox"
                        name="oneDayOption"
                        aria-label={`Row ${index + 1} One Day Option`}
                        ref={(el) => {
                          inputRefs.current[`oneDayOption-${index}`] = el;
                        }}
                        checked={Boolean(dog.oneDayOption)}
                        onChange={(event) => handleChange(index, 'oneDayOption', event.target.checked)}
                        onKeyDown={(event) => handleKeyDown(event, index, 'oneDayOption')}
                        className="size-4 cursor-pointer align-middle accent-pine-700"
                      />
                    </td>
                  </tr>
                ))}
              </tbody>
            </table>
          </div>
          <PanelFooter>
            <Button variant="secondary" onClick={() => navigate('/dogs/all')} disabled={saving}>
              Cancel
            </Button>
            <Button variant="primary" onClick={handleSubmit} loading={saving} disabled={!hunt}>
              Save dogs
            </Button>
          </PanelFooter>
        </Panel>
      </div>
    </>
  );
}

export default AddDogs;
