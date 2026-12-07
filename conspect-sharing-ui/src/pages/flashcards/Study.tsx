import { useCallback, useEffect, useState } from 'react';
import { Link as RouterLink, useParams } from 'react-router-dom';
import { Box, Button, LinearProgress, Stack, Typography } from '@mui/material';
import SchoolRounded from '@mui/icons-material/SchoolRounded';
import FlipRounded from '@mui/icons-material/FlipRounded';
import ChevronLeftRounded from '@mui/icons-material/ChevronLeftRounded';
import ChevronRightRounded from '@mui/icons-material/ChevronRightRounded';
import { PageLoader } from '../../auth';
import { useApi } from '../../useApi';
import type { SetResponse } from '../../types';
import EmptyState from '../../components/EmptyState';
import ErrorView from '../../components/ErrorView';
import PageHeader from '../../components/PageHeader';

export default function Study() {
  const { id } = useParams();
  const { data, error } = useApi<SetResponse>(`/api/flashcards/${id}/study`);
  const [index, setIndex] = useState(0);
  const [flipped, setFlipped] = useState(false);
  const total = data?.set.cards.length ?? 0;

  const go = useCallback((delta: number) => {
    if (!total) return;
    setIndex((i) => (i + delta + total) % total);
    setFlipped(false);
  }, [total]);

  useEffect(() => {
    const onKey = (e: KeyboardEvent) => {
      if (e.ctrlKey || e.metaKey || e.altKey) return;
      // Fokusuotas mygtukas/įvestis – klavišus tvarko naršyklė (pvz., Enter paspaudžia mygtuką).
      const tag = (e.target as HTMLElement | null)?.tagName;
      const native = tag === 'BUTTON' || tag === 'A' || tag === 'INPUT' || tag === 'TEXTAREA';
      if (native) return;
      if (e.key === ' ' || e.key === 'Enter') { e.preventDefault(); setFlipped((f) => !f); }
      if (e.key === 'ArrowRight') { e.preventDefault(); go(1); }
      if (e.key === 'ArrowLeft') { e.preventDefault(); go(-1); }
    };
    window.addEventListener('keydown', onKey);
    return () => window.removeEventListener('keydown', onKey);
  }, [go]);

  if (error) return <ErrorView error={error} />;
  if (!data) return <PageLoader />;
  if (total === 0) return <EmptyState>Rinkinyje nėra kortelių.</EmptyState>;
  const card = data.set.cards[index];

  const face = {
    position: 'absolute', inset: 0, display: 'grid', placeItems: 'center', p: 4, textAlign: 'center',
    borderRadius: 4, border: 1, borderColor: 'divider', backfaceVisibility: 'hidden', transition: 'transform .5s cubic-bezier(.2,.8,.2,1)',
    fontSize: '1.35rem', fontWeight: 600, whiteSpace: 'pre-wrap', boxShadow: 4,
  } as const;

  return (
    <Box sx={{ maxWidth: 720, mx: 'auto' }}>
      <PageHeader title={`Kartojimas: ${data.set.material.title}`} icon={<SchoolRounded />} />
      <Stack direction="row" spacing={2} sx={{ alignItems: 'center', mb: 2 }}>
        <Typography color="text.secondary" sx={{ whiteSpace: 'nowrap' }}>
          Kortelė <span data-testid="study-pos">{index + 1}</span> / {total}
        </Typography>
        <LinearProgress variant="determinate" value={((index + 1) / total) * 100} sx={{ flexGrow: 1, height: 8, borderRadius: 4 }} />
      </Stack>
      <Box data-testid="study-card" className={`flip-card${flipped ? ' flipped' : ''}`} tabIndex={0}
           onClick={() => setFlipped((f) => !f)}
           sx={{ position: 'relative', height: 300, perspective: '1200px', cursor: 'pointer', outline: 'none' }}>
        <Box data-testid="study-question" sx={{ ...face, bgcolor: 'background.paper', transform: flipped ? 'rotateY(180deg)' : 'none' }}>
          {card.question}
        </Box>
        <Box data-testid="study-answer" sx={{ ...face, color: '#2A1A00', bgcolor: 'secondary.light', transform: flipped ? 'rotateY(360deg)' : 'rotateY(180deg)' }}>
          {card.answer}
        </Box>
      </Box>
      <Stack direction="row" spacing={1.5} sx={{ justifyContent: 'center', mt: 3 }}>
        <Button variant="outlined" startIcon={<ChevronLeftRounded />} onClick={() => go(-1)}>Ankstesnė</Button>
        <Button variant="contained" startIcon={<FlipRounded />} onClick={() => setFlipped((f) => !f)} data-testid="study-flip">Apversti</Button>
        <Button variant="outlined" endIcon={<ChevronRightRounded />} onClick={() => go(1)} data-testid="study-next">Kita</Button>
      </Stack>
      <Typography variant="body2" color="text.secondary" sx={{ textAlign: 'center', mt: 2 }}>
        Tarpas arba Enter – apversti · ← / → – ankstesnė / kita · spustelėkite kortelę – apversti. <RouterLink to={`/materials/${id}`}>Grįžti į rinkinį</RouterLink>
      </Typography>
    </Box>
  );
}
