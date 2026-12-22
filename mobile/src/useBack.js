import { useEffect } from 'react';
import { BackHandler } from 'react-native';

export function useBack(active, onBack) {
  useEffect(() => {
    if (!active) return undefined;
    const sub = BackHandler.addEventListener('hardwareBackPress', () => {
      onBack();
      return true;
    });
    return () => sub.remove();
  }, [active, onBack]);
}
